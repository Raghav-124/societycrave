# SocietyCrave frontend

This Angular application provides the resident, chef and administrator interfaces for the SocietyCrave services. It uses the same-origin development proxy for Identity (`8081`) and Marketplace (`8082`); start both services before exercising authenticated flows.

## Requirements and local setup

- Node.js supported by the installed Angular 22 toolchain and npm from `package.json`.
- Identity and Marketplace services configured with the isolated local databases.
- Google OAuth configuration for sign-in and test-mode Razorpay configuration for online checkout.

Install the locked dependencies and start the development server:

```bash
npm ci
npm start
```

Open `http://localhost:4200`. The Angular proxy forwards Identity's `/api` and OAuth paths to port `8081`, and rewrites `/api/marketplace` requests to the Marketplace API on port `8082`. The browser does not store access tokens; authenticated requests use the Identity-issued HttpOnly cookie and Angular's XSRF header handling. Both services share the `SC-XSRF-TOKEN` cookie and `X-XSRF-TOKEN` header with matching root path and SameSite/Secure attributes. Startup verifies the session and awaits Identity's `/api/auth/csrf` endpoint before routing; logout obtains a fresh token before its protected POST, invalidates the session and expires session/access/CSRF cookies.

## Tests and production build

Run the unit suite and production build from this directory:

```bash
NG_BUILD_CACHE_STORE=sqlite npm test -- --watch=false
NG_BUILD_CACHE_STORE=sqlite npm run build -- --configuration production
```

The SQLite build-cache setting is used for the currently verified macOS/Node setup, where the default native allocator had failed. Angular CLI/Vitest unit tests do not simulate Google, map-provider or real Razorpay browser interactions; those require their external configuration and a browser verification session.

The production output is written under `dist/`. No end-to-end test framework is configured in this project.

The Join page runs explicit society/locality/city/PIN searches or an optional browser location lookup. Its interactive map shows named residential results, performs nearby queries only after an explicit user action and keeps list and marker selection on the same confirm-and-register flow. Nearby results include OSM locality/city context where tagged; if context is missing, Identity makes a cached, throttled Nominatim reverse lookup and otherwise labels the map center with rounded coordinates. OpenStreetMap contributors are attributed on the map. Public map and geocoding services are best-effort; saved Identity societies remain searchable if they are unavailable. The browser requests a current location only after permission and reports an accuracy radius; nearby coordinates are sent to the configured OSM-compatible discovery endpoint.

Admin collection APIs retain their array response bodies and provide zero-based paging (`page`, `size`, maximum page size 100) through response headers. The admin view applies bounded text/status filters and uses the response metadata to navigate pages. Google OAuth and live browser checkout require manual browser verification and are not simulated by the Angular unit suite.

## P4 resident and chef tools

The Join flow offers explicit society/locality/city/PIN text search, optional location permission and nearby radius choices of 5, 10, 25 or 50 km. Changing the radius redraws the search circle; it does not make a provider request until the resident presses the area-search action. Residents can add a missing property with an adjustable map pin and a declaration that it is residential. The interface presents similar nearby records for human review before sending a distinct record. Manual submissions remain marked unverified until an administrator reviews the property record; this review does not change the existing immediate self-declared membership rule.

`/inbox` contains order conversations, paginated notifications and saved listings/chefs. Marketplace messages use text interpolation, and notification links return to the relevant order or complaint route. Fulfilled order cards allow a resident to create or edit the one-per-order review. Marketplace cards load the chef's current visible-review average and can expand a paginated review list. Listing customization choices and special instructions are submitted with an order; the amount shown in the browser is an estimate and the Marketplace service computes and snapshots the authoritative paise amount.

Pickup codes appear only on the resident's eligible order page and are never returned by the chef-facing order APIs. A code is shown once, then stored server-side only as an HMAC. If a resident loses the displayed code while it is active, the page explains that a replacement can be requested after expiry. Cash collection and verified Razorpay payment gates remain visible in chef order management before the chef can complete pickup.

The admin dashboard can approve/reject resident-submitted society records, hide/restore reviews, see bounded pickup verification diagnostics and inspect chat only when it is linked to a selected complaint. Sensitive inspection asks for confirmation and is audited by the Marketplace service. It never displays OTP values, HMACs or payment credentials.

These pages were compiled and exercised by Angular unit tests, but this workspace could not connect the new service binaries to the configured PostgreSQL/MySQL databases, and no browser session or provider exchange was run. Until Flyway V5/V3 and both service health checks have been verified in the local application environment, treat the P4 pages as requiring manual integration verification.

## P5 AI workspace

Authenticated users can open `/assistant`. Recommendations and natural-language search require an active society membership; the backend checks membership and uses a bounded set of in-stock listings in that society. Responses are labeled as AI-assisted or deterministic fallback. Chefs identified by their Marketplace profile can create editable description drafts and review actual order/inventory statistics. A chef must inspect the draft and submit the existing listing form to save it. Resident chat can explain application workflows and use a read-only order lookup limited to the authenticated account. Marketplace administrators can request privacy-filtered complaint summaries; these are suggestions that require human review.

Shared `--sc-*` tokens in `styles.scss` define the assistant's SocietyCrave palette, surfaces, spacing, control and focus treatment. Notification polling follows authenticated session state and is stopped when that state changes. A matching-session 401 clears that session and is surfaced to the user rather than being silently ignored. See the P5 section of the repository README for endpoint and provider configuration details.

## Branding, profile and optional photo

`app-brand` reuses the local house-and-meal SVG in login, OAuth return, onboarding, resident and chef navigation, profile and admin headers; the same asset is the SVG favicon. `app-avatar` follows the server-provided display priority (custom photo, Google photo, then Unicode-aware initials), handles image load failure, and respects the saved initials-only preference. Account navigation uses the authenticated display name and Identity role.

After the resident activates society membership, first-time onboarding presents an optional photo step with **Skip for now**. It cannot block an already completed membership. The profile page supports preview, upload, replacement, removal, Google-photo restoration and initials preference. The browser restricts selection to JPG/PNG/WebP and 2 MiB for early feedback; Identity repeats validation from file bytes, decodes under image-size limits, strips source metadata by re-encoding and keeps photo content in PostgreSQL. Upload and profile preference changes are same-origin authenticated requests protected by Angular's existing XSRF interceptor. The image GET is owner-only and not cacheable by shared intermediaries. Profile upload state is applied only to the same authenticated session that initiated it, preventing a late response from restoring state after logout or account change.

The Identity API is documented in the repository README. Its additive V6 migration must be applied by Flyway in the configured isolated Identity database before deploying this build. Database restart-persistence verification is pending when the database endpoint is unavailable; no photo bytes or credentials belong in this repository.

## DEV-41 local browser identities

The development Angular build includes separate Test Resident and Test Chef buttons. They call Identity's CSRF-protected local login only when the Identity service is started with both the `local-test` profile and `SC_DEV_TEST_AUTH_ENABLED=true`. Production selects a separate auth template with no test controls. Identity and the Angular dev server must remain bound to loopback. See [`../docs/DEV41_LOCAL_TEST_AUTH.md`](../docs/DEV41_LOCAL_TEST_AUTH.md) for the safe local startup commands and separate-browser-profile workflow.
