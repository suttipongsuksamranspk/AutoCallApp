plugins {
    id("com.android.application") version "8.2.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.22" apply false
}
mkdir -p app/src/main/res/drawable
NS=$(echo "aHR0cDovL3NjaGVtYXMuYW5kcm9pZC5jb20vYXBrL3Jlcy9hbmRyb2lk" | base64 -d)
cat << EOF > app/src/main/res/drawable/ic_launcher_custom.xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="$NS"
    android:width="108dp"
        android:height="108dp"
            android:viewportWidth="108"
                android:viewportHeight="108">
                    <path android:fillColor="#D32F2F" android:pathData="M0,0h108v108h-108z" />
                        <path android:fillColor="#B71C1C" android:pathData="M54,10 A44,44 0 1,1 53.9,10 Z" />
                            <path android:fillColor="#FFFFFF" android:pathData="M36.5,32 C34.5,32 33,33.5 33,35.5 C33,57.3 50.7,75 72.5,75 C74.5,75 76,73.5 76,71.5 L76,63.5 C76,61.5 74.5,60 72.5,60 C69.5,60 66.6,59.5 63.9,58.6 C63.1,58.3 62.2,58.5 61.5,59.2 L56.5,64.2 C49.9,60.8 44.5,55.4 41.1,48.8 L46.1,43.8 C46.8,43.1 47,42.2 46.7,41.4 C45.8,38.7 45.3,35.8 45.3,32.8 C45.3,30.8 43.8,29.3 41.8,29.3 L36.5,29.3 Z" />
                                <path android:fillColor="#FFD54F" android:pathData="M66,24 L54,43 L63,43 L59,56 L73,37 L64,37 Z" />
                                </vector>
                                EOF
                                cat << EOF > app/src/main/AndroidManifest.xml
                                <?xml version="1.0" encoding="utf-8"?>
                                <manifest xmlns:android="$NS">
                                    <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
                                        <uses-permission android:name="android.permission.CALL_PHONE" />
                                            <uses-permission android:name="android.permission.READ_PHONE_STATE" />
                                                <uses-permission android:name="android.permission.ANSWER_PHONE_CALLS" />
                                                    <application
                                                            android:allowBackup="true"
                                                                    android:icon="@drawable/ic_launcher_custom"
                                                                            android:roundIcon="@drawable/ic_launcher_custom"
                                                                                    android:label="Auto Call ค่ายแดง"
                                                                                            android:theme="@style/Theme.MaterialComponents.DayNight.DarkActionBar">
                                                                                                    <activity android:name=".MainActivity" android:exported="true">
                                                                                                                <intent-filter>
                                                                                                                                <action android:name="android.intent.action.MAIN" />
                                                                                                                                                <category android:name="android.intent.category.LAUNCHER" />
                                                                                                                                                            </intent-filter>
                                                                                                                                                                    </activity>
                                                                                                                                                                            <service android:name=".FloatingControlService" android:enabled="true" android:exported="false" />
                                                                                                                                                                                    <service
                                                                                                                                                                                                android:name=".AutoCallAccessibilityService"
                                                                                                                                                                                                            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"
                                                                                                                                                                                                                        android:exported="true">
                                                                                                                                                                                                                                    <intent-filter>
                                                                                                                                                                                                                                                    <action android:name="android.accessibilityservice.AccessibilityService" />
                                                                                                                                                                                                                                                                </intent-filter>
                                                                                                                                                                                                                                                                            <meta-data android:name="android.accessibilityservice" android:resource="@xml/accessibility_service_config" />
                                                                                                                                                                                                                                                                                    </service>
                                                                                                                                                                                                                                                                                        </application>
                                                                                                                                                                                                                                                                                        </manifest>
                                                                                                                                                                                                                                                                                        EOF
                                                                                                                                                                                                                                                                                        