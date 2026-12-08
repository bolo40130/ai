# Image teaching v1

## User flow

1. The learner captures a photo or selects an image through Android's system picker.
2. The app reads image bounds before decoding, rejects inputs above the source-pixel ceiling, applies EXIF orientation, and prepares a JPEG no larger than 1600 px on its longest edge and 1.8 MB.
3. The preview exposes 90-degree rotation and centered crop presets (1:1, 4:3, 16:9, and 3:4). Editing runs off the UI thread; a failed edit preserves the previous pending image.
4. The learner explicitly presses Send to upload. Selecting or editing an image alone never sends it.
5. The managed tutor client sends the image as a bounded JPEG data URL to the signed-manifest-discovered service. The Worker validates the message shape and image byte budget before forwarding it to the provider.
6. Temporary image bytes are cleared after replacement, completion, cancellation, or activity teardown. The original source file is temporary and is deleted after preprocessing.

## Teaching contract

Image requests ask the tutor to:
- transcribe only visible text and mark uncertain or obscured content;
- provide a faithful translation;
- explain likely meaning in the visible real-world context;
- distinguish text explicitly stated from background knowledge and inference;
- avoid inventing legal duties, penalties, or administrative consequences;
- extract useful vocabulary, grammar, and practical Italian phrases.

## Boundaries

- Image requests use the managed DeepSeek tutor only; they are not silently sent to local or alternate cloud providers.
- The Worker accepts at most one JPEG image in the request and enforces a decoded-byte ceiling.
- The app does not persist the original image as a learning attachment.
- A successful Android CI run proves compilation and unit-test execution, not live provider vision support or physical-device camera behavior.
- Live end-to-end image smoke tests require production Worker deployment, provider credentials, an enabled signed manifest, and an authorized deployment environment.
