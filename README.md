# Lecture Notes

An Android app for creating and organizing lecture notes with photos.

## Features

- Create, view, edit, search, and delete notes
- Save notes locally with Room
- Capture and attach photos using CameraX
- Add transcripts and mark important moments by shaking the device
- Switch between light and dark themes
- Clean up unused photos periodically in the background

## Build

Open the project in Android Studio and run the `app` configuration on an Android
device or emulator. Camera use requires permission; sensor behavior depends on
the device hardware.

## Database test

Run the Room CRUD test on a connected device or emulator with
`gradlew.bat :app:connectedDebugAndroidTest`.
The prototype is available here: https://design.penpot.app/?screen=viewer&file-id=6609c272-5279-8153-8009-1b60b6930431&page-id=fdcbea23-47c2-8073-8009-1b6092660d91&section=interactions&frame-id=7c1cbaab-ea84-47b3-a8ac-d0eed8fb1825&index=0&share-id=5ef29bd9-3783-4798-9314-9a3828ed3f0b
