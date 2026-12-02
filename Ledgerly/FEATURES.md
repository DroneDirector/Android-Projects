# Ledgerly — features

Ledgerly is an invoicing and bookkeeping app for Android, built so the same core can run in a later PC version.

## Sales documents
- Invoices, quotes, proposals (with introduction text) and credit notes
- Automatic numbering with your own prefixes and next numbers
- Issue date, due date / valid until, optional delivery date, reference / PO number
- Line items: description, details, quantity, unit, unit price, tax rate, line discount
- Document discount, tax summary per rate, totals, paid and amount due
- Statuses: draft, sent, accepted, declined, paid, partly paid, overdue, cancelled
- Convert quotes and proposals to invoices; create credit notes from invoices; duplicate anything
- Signature lines on quotes and proposals

## PDF templates
- Classic, Modern, Minimal and Executive — all on white, with thin coloured lines only (ink-friendly)
- Company logo, full seller and buyer details, tax ID, bank details (account, IBAN, SWIFT) and payment reference
- Multi-page documents with repeated table headers and "Page X of Y"
- Live preview of the real PDF in the app

## Customers
- Name, contact person, e-mail, phone, address, tax ID, private notes
- History, invoiced total and outstanding balance per customer; one-tap e-mail and call

## Payments
- Record payments with date, method and note; remove payments; mark paid / unpaid

## Overview
- Outstanding, overdue, received this year, open quotes, customers
- Invoiced vs received chart for the last 6 months
- Getting-started checklist, backup reminder, update banner

## Account, security and cloud
- On-device account; all data encrypted with AES-256 using a key only your password can unlock
- Optional Ledgerly Cloud (Supabase): end-to-end encrypted sync — the server never sees readable data
- Sign in on a new phone to get everything back
- App lock (fingerprint, face or phone PIN) with a choice of timeout; hide amounts; block screenshots
- Optional password recovery with 3 security questions (answers never stored or sent; 5 wrong answers lock recovery for an hour)
- Optional two-step verification (authenticator app) for Ledgerly Cloud; cloud data requires the second step

## Backup and export
- Encrypted backup file (.ledgerly) saved to Google Drive, OneDrive, Dropbox, the phone or any app
- Full restore, also when setting up a new phone
- CSV export (documents, payments, customers, expenses) and all documents as PDFs

## App
- Keeps its exact screen and unsaved edits when switching apps, rotating or in split screen; reopens where you left off even if Android closed it
- Split-screen and pop-up window support
- In-app updates from the GitHub releases, with delta patching (bsdiff patches from the last 3 versions, SHA-256 verified, full-download fallback)
- Light, dark or automatic theme; phone and tablet layouts
