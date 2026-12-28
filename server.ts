import 'dotenv/config';
import express from 'express';
import path from 'path';
import { fileURLToPath } from 'url';
import { GoogleGenAI } from '@google/genai';
import { redactSensitiveText } from './src/utils/privacyRedactor.ts';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const app = express();
app.use(express.json({ limit: '10mb' }));

const PORT = Number(process.env.PORT) || 3000;
const MODEL = 'gemini-3.5-flash-lite';

function getAiClient(): GoogleGenAI | null {
  const apiKey = process.env.GEMINI_API_KEY;
  if (!apiKey || apiKey === 'MY_GEMINI_API_KEY') return null;
  return new GoogleGenAI({
    apiKey,
    httpOptions: { headers: { 'User-Agent': 'aistudio-build' } },
  });
}

const ANALYZE_SCHEMA = {
  type: 'object',
  properties: {
    title: { type: 'string', description: 'Short descriptive title (3-8 words).' },
    category: {
      type: 'string',
      enum: ['Place', 'Product', 'Event', 'Flight', 'Task', 'Receipt', 'Other'],
    },
    ocrText: {
      type: 'string',
      description: 'Clean extracted text from the screenshot with sensitive items omitted.',
    },
    confidence: {
      type: 'string',
      enum: ['high', 'medium', 'low'],
    },
    lowConfidenceFields: {
      type: 'array',
      items: { type: 'string' },
      description: 'Keys from fields that look uncertain and need user confirmation.',
    },
    fields: {
      type: 'object',
      properties: {
        name: { type: 'string', description: 'Restaurant, product, event, or task name.' },
        address: { type: 'string', description: 'Street address or location of a Place.' },
        hours: { type: 'string', description: 'Opening hours of a Place if shown.' },
        price: { type: 'string', description: 'Product price with currency symbol, e.g. $199.00.' },
        shop: { type: 'string', description: 'Merchant, store, or retailer name.' },
        date: { type: 'string', description: 'Event, flight, or receipt purchase date.' },
        time: { type: 'string', description: 'Event or flight departure time.' },
        place: { type: 'string', description: 'Event venue or location.' },
        route: { type: 'string', description: 'Flight airport route, e.g. SFO → HND.' },
        gate: { type: 'string', description: 'Flight departure gate.' },
        seat: { type: 'string', description: 'Flight seat number.' },
        flightNumber: { type: 'string', description: 'Flight number, e.g. JL001.' },
        dueDate: { type: 'string', description: 'Task deadline or due date.' },
        requester: { type: 'string', description: 'Person who requested the task.' },
        total: { type: 'string', description: 'Receipt total amount paid with currency symbol.' },
        links: { type: 'string', description: 'Website URL only if explicitly present.' },
        phone: { type: 'string', description: 'Telephone number only if explicitly present.' },
        email: { type: 'string', description: 'Email address (contains @) only if explicitly present.' },
      },
    },
  },
  required: ['title', 'category', 'ocrText', 'confidence', 'lowConfidenceFields', 'fields'],
};

const SEARCH_SCHEMA = {
  type: 'object',
  properties: {
    answer: {
      type: 'string',
      description: 'Direct, helpful 1-2 sentence answer synthesized from the matching screenshots.',
    },
    matches: {
      type: 'array',
      items: {
        type: 'object',
        properties: {
          screenshotId: { type: 'string' },
          reason: { type: 'string' },
          relevance: { type: 'string', enum: ['high', 'medium'] },
        },
        required: ['screenshotId', 'reason', 'relevance'],
      },
    },
  },
  required: ['answer', 'matches'],
};

const VALID_CATEGORIES = new Set([
  'Place',
  'Product',
  'Event',
  'Flight',
  'Task',
  'Receipt',
  'Other',
]);

app.post('/api/analyze', async (req, res) => {
  try {
    const { text, imageBase64, mimeType, redactOptions } = req.body ?? {};
    if (!text && !imageBase64) {
      return res.status(400).json({ error: 'Provide screenshot text or an image to analyze.' });
    }

    const ai = getAiClient();
    if (!ai) {
      return res.status(503).json({
        error: 'Gemini API key is not configured on the server. Check Settings > Secrets.',
      });
    }

    const safeInputText =
      typeof text === 'string' ? redactSensitiveText(text.slice(0, 8000), redactOptions).redactedText : '';

    const systemInstruction =
      'You are SnapVault Screenshot Intelligence. Extract structured, actionable facts from a mobile screenshot or its OCR text. ' +
      'Choose exactly one category: Place, Product, Event, Flight, Task, Receipt, or Other. ' +
      'Never include credit card numbers, passwords, or one-time verification codes in ocrText or fields—replace them with [REDACTED]. ' +
      'Populate only relevant fields for that category. If a date, price, gate, or address is ambiguous or partially cut off, list that field key in lowConfidenceFields and set confidence to medium or low.';

    const inputPayload = imageBase64
      ? [
          {
            type: 'image' as const,
            mime_type: typeof mimeType === 'string' ? mimeType : 'image/png',
            data: String(imageBase64).replace(/^data:[^;]+;base64,/, ''),
          },
          {
            type: 'text' as const,
            text:
              'Read the text in this screenshot, classify it, and extract structured fields as JSON.' +
              (safeInputText ? `\nAdditional note: ${safeInputText}` : ''),
          },
        ]
      : `Classify this redacted screenshot OCR text and extract structured fields as JSON:\n\n${safeInputText}`;

    let parsed: Record<string, unknown> | null = null;
    let lastError = '';

    // Per Section 5: wrong format is rejected and retried once
    for (let attempt = 0; attempt < 2; attempt++) {
      try {
        const interaction = await ai.interactions.create({
          model: MODEL,
          input: inputPayload,
          system_instruction: systemInstruction,
          generation_config: { thinking_level: 'minimal' },
          response_format: {
            type: 'text',
            mime_type: 'application/json',
            schema: ANALYZE_SCHEMA,
          },
          store: false,
        });

        const rawJson = interaction.output_text?.trim();
        if (!rawJson) {
          lastError = 'Empty response from Gemini.';
          continue;
        }
        const candidate = JSON.parse(rawJson);
        if (
          candidate &&
          typeof candidate.title === 'string' &&
          VALID_CATEGORIES.has(candidate.category) &&
          typeof candidate.fields === 'object'
        ) {
          parsed = candidate;
          break;
        }
        lastError = 'Structured fields failed schema check.';
      } catch (err) {
        lastError = err instanceof Error ? err.message : String(err);
      }
    }

    if (!parsed) {
      return res.status(502).json({ error: `AI extraction failed: ${lastError}` });
    }

    // Double-check redaction on returned OCR text
    const ocrCandidate = typeof parsed.ocrText === 'string' ? parsed.ocrText : safeInputText;
    const redactionCheck = redactSensitiveText(ocrCandidate, redactOptions);

    // Strip empty strings from fields map
    const cleanFields: Record<string, string> = {};
    const rawFields = (parsed.fields || {}) as Record<string, unknown>;
    for (const [k, v] of Object.entries(rawFields)) {
      if (typeof v === 'string' && v.trim().length > 0) {
        cleanFields[k] = v.trim().slice(0, 240);
      }
    }

    return res.json({
      title: String(parsed.title).trim().slice(0, 160),
      category: parsed.category,
      ocrText: redactionCheck.redactedText.slice(0, 8000),
      redactedCount: redactionCheck.redactedCount,
      redactedTypes: redactionCheck.redactedTypes,
      confidence:
        parsed.confidence === 'high' || parsed.confidence === 'medium' || parsed.confidence === 'low'
          ? parsed.confidence
          : 'high',
      lowConfidenceFields: Array.isArray(parsed.lowConfidenceFields)
        ? parsed.lowConfidenceFields
            .filter((x): x is string => typeof x === 'string')
            .slice(0, 10)
        : [],
      fields: cleanFields,
    });
  } catch (error) {
    console.error('Error in /api/analyze:', error);
    const message = error instanceof Error ? error.message : 'Unexpected server error';
    return res.status(500).json({ error: message });
  }
});

app.post('/api/search', async (req, res) => {
  try {
    const { query, items } = req.body ?? {};
    if (typeof query !== 'string' || !query.trim()) {
      return res.status(400).json({ error: 'Search question is required.' });
    }
    if (!Array.isArray(items) || items.length === 0) {
      return res.json({ answer: 'No screenshots in your library yet.', matches: [] });
    }

    const ai = getAiClient();
    if (!ai) {
      return res.status(503).json({
        error: 'Gemini API key is not configured on the server. Check Settings > Secrets.',
      });
    }

    const compactCatalog = items.slice(0, 80).map((item: Record<string, unknown>) => ({
      id: item.id,
      title: item.title,
      category: item.category,
      fields: item.fields,
      excerpt: typeof item.ocrText === 'string' ? item.ocrText.slice(0, 280) : '',
    }));

    const interaction = await ai.interactions.create({
      model: MODEL,
      input: `User question: "${query.trim()}"\n\nScreenshot library index:\n${JSON.stringify(compactCatalog)}`,
      system_instruction:
        'You answer natural-language questions over a personal screenshot library. ' +
        'Return only screenshot IDs that genuinely answer or match the question, ordered by relevance. ' +
        'Compute sums or compare prices/dates accurately when asked. Keep the answer concise (1-2 sentences).',
      generation_config: { thinking_level: 'minimal' },
      response_format: {
        type: 'text',
        mime_type: 'application/json',
        schema: SEARCH_SCHEMA,
      },
      store: false,
    });

    const rawJson = interaction.output_text?.trim() || '{"answer":"No matching screenshots found.","matches":[]}';
    const parsed = JSON.parse(rawJson);
    return res.json({
      answer: typeof parsed.answer === 'string' ? parsed.answer : 'Search completed.',
      matches: Array.isArray(parsed.matches) ? parsed.matches : [],
    });
  } catch (error) {
    console.error('Error in /api/search:', error);
    const message = error instanceof Error ? error.message : 'Natural language search failed';
    return res.status(500).json({ error: message });
  }
});

async function startServer() {
  if (process.env.NODE_ENV !== 'production') {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distPath = path.resolve(__dirname, 'dist');
    app.use(express.static(distPath));
    app.get('*', (_req, res) => {
      res.sendFile(path.join(distPath, 'index.html'));
    });
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`SnapVault server listening on http://localhost:${PORT}`);
  });
}

startServer();
