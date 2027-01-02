# Store material for Ball Puzzle and Ring Toss

| Path | Use |
|---|---|
| `ball-puzzle/`, `ring-toss/` | Screenshots for each store, icons, and the Google Play banner |
| `privacy-policy.html`, `support.html` | The public pages both stores ask for, covering both games |
| `make-graphics.py` | Rebuilds the screenshots and banners from raw phone screenshots |

## Signing the Android bundles

1. Create one upload key. It asks for a password:

       mkdir -p ~/Keystores
       keytool -genkeypair -keystore ~/Keystores/pocket-toys-upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000

2. Put `keystore.properties` in the repository's root. Git ignores it:

       storeFile=/Users/<you>/Keystores/pocket-toys-upload.jks
       storePassword=<password>
       keyAlias=upload
       keyPassword=<password>

3. `./gradlew :apps:ballpuzzle:bundleRelease :apps:ringtoss:bundleRelease` writes signed bundles to
   `apps/<game>/build/outputs/bundle/release/`. Without the file the bundles are unsigned, and Google Play refuses them.

Keep the key and its password somewhere safe. Every update needs them.
