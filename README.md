# Cloudflare Replace Manager (Android)

A deliberately minimal Android app for one task: connect to an existing Cloudflare Worker and replace its `index.js` module.

## Included
- Account ID, Worker name, API Token fields
- Connect check against the selected Worker
- Android document picker restricted to a file named `index.js`
- Replace Worker module content using Cloudflare's multipart content endpoint
- Local API token encryption using Android Keystore (AES-GCM)
- No DNS, GitHub, folders, Secrets management, or unrelated features

## Cloudflare token
Create a Cloudflare API Token with the minimum permission needed for the target account:
- Account > Workers Scripts > Read and Account > Workers Scripts > Write

The app does not ask for Global API Key. Keep the token private.

## Important behavior
- The selected file must be named exactly `index.js`.
- The app expects an ES module Worker containing `export default`.
- Replace uses `PUT /accounts/{account_id}/workers/scripts/{script_name}/content` with multipart metadata. It is intended to replace script content rather than manage account settings or bindings.
- Always keep a separate backup of the current `index.js` before replacing it.
- Successful API acceptance is not a substitute for testing the deployed Worker endpoint.

## Build
Open this folder in Android Studio and build `app` with `assembleDebug`.
The project uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21, compileSdk 35, Java 17.
