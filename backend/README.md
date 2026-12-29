# RONAK AI TEAM — Instagram webhook starter

This folder is a backend starter added alongside the existing Android app. It does not change the Kotlin/Compose application.

## What is included
- `GET /health` health check
- `GET /webhook` Meta webhook verification
- `POST /webhook` webhook receiver with HMAC signature verification when `META_APP_SECRET` is configured
- Draft-only foundation: it does not send Instagram messages, publish posts, or store message contents

## Run locally
Requires Node.js 20+.

1. Copy `.env.example` to `.env`.
2. Set a long random `META_VERIFY_TOKEN` and your Meta app secret in the private environment.
3. Run `npm install`, then `npm start`.
4. Expose the server through HTTPS using a trusted deployment host/tunnel and set the Meta callback URL to `https://YOUR_HOST/webhook`.

Never commit `.env`, access tokens, app secrets, passwords, or OTPs.

## Meta setup still required
- Create/configure a Meta developer app and add the relevant Instagram messaging product.
- Use an eligible Instagram professional account (Creator/Business) and follow Meta's current account-linking, permission, webhook-subscription, and review requirements.
- Configure the callback URL and the exact same verification token.
- Keep all tokens and secrets in the hosting provider's environment variables.

Eligibility, permissions, review requirements, and available messaging features depend on Meta's current policies and account setup. This repository alone does not connect an Instagram account or deploy a public webhook.

## Safety and privacy
The starter acknowledges webhook events only. It intentionally does not reply automatically. A future assistant should generate a suggested reply for the account owner to review and approve before sending. Do not log or retain private message contents unless there is a clear need, user notice, and appropriate safeguards.
