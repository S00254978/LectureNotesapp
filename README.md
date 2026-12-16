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
