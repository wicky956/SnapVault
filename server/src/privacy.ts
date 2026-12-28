/** A draft. A lawyer should check it before the public launch. */
export function privacyPage(contactEmail: string): string {
  return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>SnapVault privacy policy</title>
<style>
body { font: 17px/1.6 system-ui, sans-serif; max-width: 42rem; margin: 0 auto; padding: 1.5rem; color: #0f172a; background: #f8fafc; }
h1, h2 { line-height: 1.25; }
@media (prefers-color-scheme: dark) { body { color: #e2e8f0; background: #0b1220; } a { color: #93b4fd; } }
</style>
</head>
<body>
<h1>SnapVault privacy policy</h1>
<p>SnapVault sorts your screenshots. It has no accounts and does not ask for your name.</p>

<h2>What stays on your phone</h2>
<p>Your pictures never leave your phone. The app reads only the screenshots folder, or the pictures you choose or share. The text in them, their type, details, folders and reminders are kept on your phone. You can export or delete all of it in the app under Settings.</p>

<h2>What is sent for AI details</h2>
<p>If you turn on AI details, the text of a screenshot is sent to our server and to OpenAI, which finds the name, date, price and similar details. Card numbers, passwords and one-time codes are taken out on your phone first, as far as the app recognizes them. The picture is never sent. We do not store this text on our server. OpenAI does not use it to train its models and may keep it for up to 30 days to detect abuse. You can turn AI details off at any time under Settings.</p>

<h2>What our server keeps</h2>
<p>A coded number for your phone, or for your purchase, with how many analyses you used. It is deleted within two years.</p>

<h2>Purchases</h2>
<p>Google Play handles payments. We receive a purchase code to check that your plan is active, and never your card details.</p>

<h2>Ads</h2>
<p>The free version shows ads from Google AdMob, which uses device information such as the advertising ID. Where the law asks for it, you choose first whether ads may be personalized. No text or type of your screenshots goes to the ad network. Pro has no ads.</p>

<h2>Contact</h2>
<p>To ask a question or have data deleted, write to <a href="mailto:${contactEmail}">${contactEmail}</a>.</p>
</body>
</html>`;
}
