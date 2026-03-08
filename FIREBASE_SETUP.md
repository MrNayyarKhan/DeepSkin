# 🔥 Firebase Setup for DeepSkin

Follow these steps to connect your app with Firebase:

## Step 1: Create Firebase Project
1. Go to [Firebase Console](https://console.firebase.google.com/)
2. Click **"Create a project"** (or "Add project")
3. Name it **"DeepSkin"** → Click Continue
4. Disable Google Analytics (optional) → Click **Create Project**

## Step 2: Add Android App to Firebase
1. In your Firebase project, click the **Android icon** (🤖)
2. Enter package name: **`com.example.deepskin`**
3. App nickname: **DeepSkin**
4. Click **Register App**

## Step 3: Download google-services.json
1. Click **Download google-services.json**
2. **Replace** the placeholder file at:
   ```
   app/google-services.json
   ```
   with the downloaded file.

## Step 4: Enable Email/Password Authentication
1. In Firebase Console → **Build** → **Authentication**
2. Click **Get Started**
3. Go to **Sign-in method** tab
4. Enable **Email/Password** → Click **Save**

## Step 5: Enable Realtime Database
1. In Firebase Console → **Build** → **Realtime Database**
2. Click **Create Database**
3. Choose your location → Click **Next**
4. Select **Start in test mode** → Click **Enable**

## Step 6: Set Database Rules (Optional - for production)
In Realtime Database → **Rules** tab, set:
```json
{
  "rules": {
    "users": {
      "$uid": {
        ".read": "$uid === auth.uid",
        ".write": "$uid === auth.uid"
      }
    }
  }
}
```
This ensures each user can only read/write their own data.

## Step 7: Build the App
1. Open the project in Android Studio
2. Wait for Gradle sync to complete
3. Click **Build → Rebuild Project**
4. Run on your device/emulator

## Database Structure
```
users/
  {userId}/
    name: "John Doe"
    email: "john@example.com"
    createdAt: 1709856000000
    scanHistory/
      {pushId}/
        diseaseName: "mel"
        diseaseFullName: "Melanoma"
        confidence: 0.95
        severity: "High Risk"
        isCancerous: true
        recommendation: "URGENT..."
        timestamp: 1709856000000
```

