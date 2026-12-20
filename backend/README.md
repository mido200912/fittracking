# FitTrack AI — Node.js + MongoDB Backend

Backend API for **FitTrack AI** built with Node.js (ESM + TypeScript), Express 5, Mongoose (MongoDB), Zod, Argon2id, and an Upstash Redis / In-Memory store.

## Quick Start

1. Copy `.env.example` to `.env` and fill in:
   - `MONGODB_URI` (local MongoDB or MongoDB Atlas M0 free tier)
   - `JWT_ACCESS_SECRET` & `JWT_REFRESH_SECRET` (32+ random characters)
   - Up to 5 free OpenRouter API keys (`OPENROUTER_API_KEY_1..5`)
   - Groq free API key(s) (`GROQ_API_KEY_1..2`)
2. Install dependencies:
   ```bash
   npm install
   ```
3. Seed starter exercises & Egyptian/Arabic foods into MongoDB:
   ```bash
   npm run seed
   ```
4. Start development server:
   ```bash
   npm run dev
   ```
5. Run automated tests (uses `mongodb-memory-server`, no external DB needed):
   ```bash
   npm test
   ```
