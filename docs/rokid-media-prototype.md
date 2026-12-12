# Rokid media sharing (prototype)

This phone-app feature does not use an OpenClaw gateway. It does not send anything automatically or expose your glasses or Motorola gallery to Dot.

1. In Clawsses, tap **Rokid media**.
2. Choose **Take glasses photo** when the glasses are connected, or **Pick photo or video** for a file already imported through Hi Rokid > Gallery.
3. Review the selected file and tap **Share…**. If Android offers the intended destination, choose it and review before sending. If the same Dot isn't available in the share sheet, open your existing Dot chat and attach the item manually. For a newly captured photo, choose **Save photo to Files** first. For clips the chat won't accept, attach a frame as a still image instead.

## Build and verify

Run `./gradlew :phone-app:assembleDebug` with JDK 17 and Android SDK 34. Follow the existing project's Rokid pairing configuration; do not publish an APK built with personal signing material or embedded Rokid credentials. GitHub Actions builds without Rokid credentials and sets `-ProkidPrototype=true`. That option creates a separate Android app called **Clawsses Rokid Prototype** so you can leave your existing installation in place. Download the `rokid-media-prototype-apks` artifact from the Actions run, unzip it, and open `rokid-media-prototype-debug.apk`. Direct glasses pairing depends on your device and Rokid configuration. The imported-media picker does not require a gateway.

Device checks: verify the picker with one imported JPEG and one short MP4; verify the chooser opens only on request; select the intended private conversation and confirm receipt; verify a new glasses photo with OpenClaw disconnected; verify a useful message when the glasses are disconnected or a capture times out. This prototype does not implement automatic gallery sync, glasses-triggered video recording, or camera control from Dot.
