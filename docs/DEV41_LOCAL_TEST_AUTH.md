# DEV-41 local test authentication

DEV-41 adds two fixed development identities to the existing Identity login flow. It does not add a service, password store, admin role, test-only Marketplace authorization path, or production login endpoint.

## Safety gates

The Identity endpoint is registered only when both conditions are true:

- Spring profile `local-test` is active.
- Environment variable `SC_DEV_TEST_AUTH_ENABLED=true` is set.

The flag defaults to `false`. Identity refuses startup if the flag is enabled without `local-test`, or if a production profile (`prod` / `production`) is active at the same time. Under `local-test`, Identity binds to `127.0.0.1` and disables forwarded-header rewriting. The endpoint checks the actual servlet peer address and does not use `Forwarded` or `X-Forwarded-For` for its loopback decision. Keep the Angular development server bound to loopback as well.

The Angular development build shows the buttons `Continue as Test Resident` and `Continue as Test Chef`. Production uses a separate auth-page template that has no test controls; the built browser assets are checked for the test button labels. The backend gate remains authoritative even if a browser bundle is altered.

## Fixture isolation

The explicit fixture strategy uses reserved records in the configured local Identity PostgreSQL database. It does not require a migration or a second database. The fixture namespace is `provider=dev41-test`, `source=DEV41_TEST`, and `external_place_id=DEV41_TEST_SOCIETY`. It contains exactly the fixed subjects `resident` and `chef`, each with a generated, distinct Identity UUID and an ACTIVE membership in `DEV-41 Local Test Society`. The test Chef identity retains the ordinary `RESIDENT` Identity role and can use resident APIs; chef capabilities still require the existing Marketplace chef-onboarding flow.

Initialization inserts only missing rows in that reserved namespace and can be rerun safely. It never searches by or updates a Google email, and it never creates Marketplace records. Marketplace listings, inventory, chats and orders created during manual testing remain ordinary Marketplace records associated with the isolated fixture society and the test user UUIDs. They persist until an operator removes them through existing application workflows. Review the configured local databases before enabling the flag; do not point this profile at production data. No automatic fixture deletion is provided.

## Session and API behavior

`POST /api/dev/test-auth/login` accepts `{"identity":"RESIDENT"}` or `{"identity":"CHEF"}`. It is CSRF protected and rejects invalid identities and non-loopback peers. The controller installs an OIDC-shaped principal whose issuer is reserved for local testing, rotates the session identifier and CSRF token, saves the context through the same session repository as OAuth login, then issues the regular signed `SC_ACCESS_TOKEN` using the user's current database role. `/api/auth/me`, active-membership checks, Marketplace JWT authentication and logout continue through existing endpoints. The local issuer maps only to the reserved `dev41-test` database provider; it cannot create a Google user or trigger the Google admin-email bootstrap.

The frontend first calls `/api/auth/csrf`, posts the selected identity using Angular's XSRF header, then reloads `/api/auth/me` and initializes a fresh CSRF token. The Test Chef button routes to the existing `/chef` onboarding page. Create that Marketplace chef profile once using the active DEV-41 society, then use a second independent browser profile for Test Resident to browse, order and exercise the existing test payment or cash-on-pickup flow. The same browser cookie jar cannot hold both account sessions in separate tabs; use separate Firefox containers, browser profiles or one normal and one private window.

## macOS startup

Use the existing environment file without printing its contents. Confirm that it points only to the local development databases and already supplies the normal Identity/Marketplace secrets; DEV-41 introduces no new credentials.

Terminal 1, Identity:

```bash
cd /Users/raghavagrawal/Downloads/oursociety/societyCrave-github/services/identity-service
set -a
source /Users/raghavagrawal/Downloads/oursociety/societycrave-local-env.sh
set +a
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
export PATH="$JAVA_HOME/bin:$PATH"
export SPRING_PROFILES_ACTIVE=local-test
export SC_DEV_TEST_AUTH_ENABLED=true
mvn spring-boot:run
```

On first opted-in startup the Identity ApplicationRunner inserts only missing DEV-41 fixture rows. Check the startup log for Flyway/Hibernate success and verify `http://localhost:8081/api/health` returns HTTP 200. No test-user credentials are used; buttons select from the two fixed identities.

Terminal 2, Marketplace, in a separate shell (the local-only profile applies only to Identity):

```bash
cd /Users/raghavagrawal/Downloads/oursociety/societyCrave-github/services/marketplace-service
set -a
source /Users/raghavagrawal/Downloads/oursociety/societycrave-local-env.sh
set +a
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
export PATH="$JAVA_HOME/bin:$PATH"
mvn spring-boot:run
```

Terminal 3, Angular on loopback:

```bash
cd /Users/raghavagrawal/Downloads/oursociety/societyCrave-github/frontend
npm start -- --host 127.0.0.1
```

Open `http://localhost:4200/login`. Use two independent browser profiles: sign in as Test Chef in one and Test Resident in the other. In the chef profile, complete the existing chef onboarding once, create an in-stock listing and leave it active. In the resident profile, confirm resident browsing still works, place an order using the permitted existing payment options and verify the chef can access only its own order. Do not test with live payment credentials or real-money transactions.

## Disable and production checks

Stop only the Identity process started for this exercise. Start Identity normally after unsetting both opt-ins:

```bash
unset SC_DEV_TEST_AUTH_ENABLED
unset SPRING_PROFILES_ACTIVE
mvn spring-boot:run
```

With the flag unset, `LocalTestAuthController`, fixture services and fixture initialization are not registered. For a production build run `NG_BUILD_CACHE_STORE=sqlite npm run build -- --configuration production` from `frontend/`; a text search of the generated browser bundle for `Continue as Test Resident` and `Continue as Test Chef` should return no matches. A startup configured with `SC_DEV_TEST_AUTH_ENABLED=true` and `SPRING_PROFILES_ACTIVE=prod` or `production` is expected to fail closed. Automated tests cover those configuration gates; the production deployment itself still needs its normal release verification.

## Limits

This implementation is a local testing convenience, not an identity provider or a production feature. Keep Identity and Angular bound to loopback, use only local test databases, and review any manually created Marketplace data in the DEV-41 society before sharing the database. It does not pre-create a Marketplace chef, listings, payments, or orders, does not bypass active membership, and does not impersonate administrators. Google OAuth remains available through the existing flow.
