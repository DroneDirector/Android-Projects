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

## Expenses
- Expenses tab with supplier, date, total, MVG (25 % / 12.5 % / none / custom), net, payment method, notes
- Your own categories; filter by period (this month, last month, this year, all) and category; search
- Receipt photos from the camera or gallery (several per expense), encrypted on the phone and in the cloud
- On-device receipt reading (supplier, date, total, MVG) for Faroese, Danish, Nordic, German and English receipts

## Products & services
- Saved items with price, unit, tax rate and item number; pick them on any document; save new lines as products

## Recurring invoices
- Weekly to yearly schedules with end date, payment terms, draft or ready-to-send, pause, "Create one now"
- Created automatically when the app opens (catches up), with a notification on the day

## Deposits
- Request a deposit (any %) on a quote or proposal; deposit invoices are subtracted from the final invoice

## Payment reminders
- Notifications before the due date and repeatedly when overdue (your choice of timing)
- One-tap reminder e-mail with your own subject and message

## Reports & bookkeeping
- MVG return per period: sales and output MVG per rate, purchases and input MVG, amount to pay or get back
- Profit & loss (excl. MVG): sales, credit notes, revenue, expenses by category, result and margin; month-by-month chart; cash in and out
- Unpaid invoices by age (not due, 1–30, 31–60, 61–90, 90+ days) and by customer; sales by customer
- Periods: month, MVG period (length adjustable), quarter, year, last year, custom dates
- PDF report and CSV spreadsheet for the accountant

## Languages
- App in English, Danish and Faroese (follows the phone or chosen in Settings)
- Documents in English, Danish or Faroese — company default plus a choice per customer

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

## Windows version
- Installer (MSI) for Windows 10/11, per-user (no admin needed), Start-menu shortcut
- Same screens and features as the phone app, with a side navigation bar and resizable window
- Same encrypted data format; Ledgerly Cloud keeps phone and PC in sync; backup files work on both
- "Stay signed in" protected by Windows' own data protection (DPAPI)
- PDFs with embedded Windows fonts (Faroese and Danish letters print correctly); print via the Windows print dialog
- In-app updates download and run the new installer
- Not on PC: camera, receipt reading, app lock and payment-reminder notifications (phone features)

## App
- Keeps its exact screen and unsaved edits when switching apps, rotating or in split screen; reopens where you left off even if Android closed it
- Split-screen and pop-up window support
- In-app updates from the GitHub releases, with delta patching (bsdiff patches from the last 3 versions, SHA-256 verified, full-download fallback)
- Light, dark or automatic theme; phone and tablet layouts
