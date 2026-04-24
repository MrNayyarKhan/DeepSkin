# DeepSkin Android App

DeepSkin is an Android app for skin lesion image analysis using a local TorchScript model and optional cloud services for authentication/chat.

## Tech Stack

- Kotlin + Jetpack Compose
- PyTorch Mobile (`org.pytorch:pytorch_android_torchvision_lite`)
- Firebase Authentication
- Google Sign-In
- Gradle Kotlin DSL

## Project Structure

- `app/src/main/java/com/example/deepskin/` - app source code
- `app/src/main/assets/deepskin_model_ts.pt` - local AI model (required, not committed to git)
- `app/src/main/assets/class_names.txt` - class mapping for model outputs
- `app/src/main/res/` - Android resources

## Prerequisites

- Android Studio (latest stable)
- Android SDK installed
- JDK 17 (recommended for modern Android Gradle Plugin)
- Internet access for dependency download

## Required Setup After Clone

1. Clone repo and open in Android Studio.
2. Add your Firebase config file:
   - Place `google-services.json` in `app/google-services.json`
3. Add the local model file used by inference:
   - Place `deepskin_model_ts.pt` in `app/src/main/assets/deepskin_model_ts.pt`
4. Make sure `local.properties` contains your SDK path (Android Studio usually creates this automatically).
5. Sync Gradle.

### Quick setup check

Before running, confirm these files exist:

- `app/google-services.json`
- `app/src/main/assets/deepskin_model_ts.pt`

## Build and Run

### Android Studio

- Open project
- Select device/emulator
- Run app

### Command line

```bash
cd /path/to/DeepSkin
./gradlew clean assembleDebug
```

Generated debug APK path:

- `app/build/outputs/apk/debug/app-debug.apk`

## Notes

- `google-services.json` and `app/src/main/assets/*.pt` are intentionally excluded from git.
- If `google-services.json` is missing, Firebase features (auth/sign-in/save) will fail.
- If `deepskin_model_ts.pt` is missing, skin analysis inference will not work.
- Do not commit secrets (API keys, private service configs).

