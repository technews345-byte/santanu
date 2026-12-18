# PriceRaahi privacy policy

_Last updated: 5 December 2026_

PriceRaahi helps you track product prices. It collects as little as possible.

## On your phone
- Tracked products, recorded prices, alerts and settings are stored on your phone, in app-private storage.
- They are excluded from cloud backup and device transfer.
- The price-server sign-in token is encrypted with a key held in the Android Keystore.

## The floating bubble (Display over other apps)
- The bubble only appears after you switch it on.
- It runs as a foreground service with a visible notification, and you can switch it off at any time.

## The price reader (Accessibility), optional
If you turn it on:
- From system window events it notes only **which app is in front**, so the bubble shows only over shopping apps.
- It reads screen text **only when you tap the bubble**, and only in supported shopping apps (Amazon, Flipkart, Myntra, Meesho, AJIO, Tata CLiQ, Nykaa) or in a browser whose address bar shows a supported store.
- It skips password fields and all text input fields.
- It never taps, types or buys anything. It never records or uploads the screen.
- What it reads is shown to you. Only a price you choose to save is kept.

You can turn it off in Android Settings → Accessibility at any time.

## The price server, optional
If you connect a PriceRaahi price server:
- **What is sent:** the product links you track, the prices you choose to save, your target prices, and an anonymous device account. No name, email, phone number or location.
- **Who sees your saved prices:** prices you save are visible only to you. Prices the server gets from store APIs are shared between everyone tracking that product.
- **What the server does:** it checks prices through authorised store APIs (Amazon Product Advertising API, Flipkart Affiliate API) and sends you alerts.
- **Push notifications:** if your server has them turned on, it stores a Firebase Cloud Messaging token.
- **Retention:** data is kept until you delete it.

## Deleting your data
**Profile → Delete my data and account** deletes everything on the phone and, if a server is connected, your server account with your tracking, alerts, notifications and saved prices.

## What PriceRaahi never does
- Collect banking details, card numbers, passwords or payment information.
- Read apps other than the supported shopping apps.
- Record the screen.
- Sell data.
- Show advertising or include analytics SDKs.

## Contact
Questions: open an issue in the PriceRaahi repository.
