# SnapVault server

Turns the text of a screenshot into details for the Android app: name, date, place, price and so on. It never gets a picture. It keeps the AI key off the phone, checks Pro purchases with Google Play, limits use, and accepts only the app from Google Play. It stores counts, never the text of a screenshot.

It runs on AWS: one Lambda function with its own HTTPS address, and one DynamoDB table. The keys are in Parameter Store. `template.yaml` describes all of it and lists the settings. The free and Pro limits are in `src/limits.ts`.

## Setup for testing

You need an OpenAI API key with credit. In [CloudShell](https://console.aws.amazon.com/cloudshell/home) in AWS, get this repository there, go to this folder and run:

```sh
npm ci
PATH="$PWD/node_modules/.bin:$PATH" sam build
./setup.sh
```

It asks for two email addresses and the key, which it saves in Parameter Store. The first address gets the bill alerts. The second is public: it is in the privacy policy at `ServerUrl` followed by `privacy`. Test builds are allowed, and low daily totals keep the AI bill small. The server goes to the region that CloudShell is in. New AWS accounts may use only the one that AWS gave them.

At the end it prints the server's address. Put it in `snapvault.testServerUrl` in `../android/gradle.properties`.

Run `./setup.sh` again to update the server or change the key.

To change another setting, run the `sam deploy` command from `setup.sh` with the new values. The app needs no update.

## Before the public launch

The release gets its own AWS account on the Paid plan, with its own OpenAI key. The test server stays separate, so tests never touch the users' limits.

Google's checks of the app and of purchases need a Google Cloud project, even though the server is on AWS.

1. In Play Console, open the Play Integrity API page of the app and link a Google Cloud project. In that project, turn on the Google Play Android Developer API.
2. In the same project, create a service account with the role Service Usage Consumer, and make a JSON key for it.
3. In Play Console, under Users and permissions, invite the service account's email address and let it view financial data, orders and subscriptions.
4. In CloudShell of the AWS account for the release, get this folder ready as for testing. Upload the key file as `google-service-account.json` and run `./setup.sh release`. It saves the file in Parameter Store, removes it from CloudShell, and creates a server that accepts only the app from Google Play.
5. Put the address it prints in `snapvault.serverUrl` in `../android/gradle.properties`.
6. Put the Google Cloud project number in `snapvault.cloudProjectNumber` in the same file.
7. Have the text in `src/privacy.ts` checked by a lawyer.
8. When testing is over, delete the test server: `sam delete --stack-name snapvault` in the CloudShell of the test account. AWS closes Free plan accounts after 6 months or when the credits run out.

## Tests

```sh
npm ci
npm run check
npm test
```

The limits test runs only when `AWS_ENDPOINT_URL_DYNAMODB` points to [DynamoDB local](https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/DynamoDBLocal.html).
