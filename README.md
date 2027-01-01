# Dead utils

An Android app that keeps WhatsApp messages you might otherwise lose and makes your WhatsApp media easier to browse.

## Features

### Messages graveyard

Saves incoming WhatsApp messages from their notifications and marks the ones that are later deleted. Turn off **Show only tombstones** to see every saved message, not just the deleted ones.

Voice messages are copied into the app when they arrive, so you can still play the ones that are later deleted. Copies of deleted messages are kept; all others are removed after a day.

### Media Visualizer

Choose a folder, and the app finds the audio, images and videos in it and its subfolders, then groups them by type and day.

- Play audio files, including voice notes, in the app. Images and videos are only listed.
- Read what is said in an audio file while it plays, and copy the text.
- Sort by latest or oldest first.
- New files appear by themselves within seconds while the app is open.
- Open media from the last 7 days straight from the home screen.

### Media Cleaner

Finds photos you don't need with AI: one that runs on your own computer with [Ollama](https://ollama.com), Google's [Gemini](https://ai.google.dev), or Anthropic's [Claude](https://platform.claude.com). Choose the dates, and the AI looks at each photo and estimates:

- how likely it is a core memory, in percent;
- how likely it holds something important, such as a PIN code in a screenshot, in percent;
- how many people are in it.

Filter by these values, untick the photos you want to keep, and delete the rest. You can move them to the trash, or delete them permanently.

It looks at the photos in your gallery. Turn on **Include hidden photos** to add those in your media directory that the gallery doesn't show, such as WhatsApp photos when **Media visibility** is off. Android can't move these to the trash, so they can only be deleted permanently. WhatsApp's stickers and viewed statuses are left out.

Each picture is only sent to the AI once: the app remembers its values, even if you change the model, and recognises copies of it by a hash of the file. To scan pictures again, tap **Scan all again**, or **Choose photos to scan again** to tick them one by one.

In the settings, under **AI**, choose how many photos are scanned at the same time, from 1 to 10.

### AI chat

Chat with the same AI. Answers appear while they are written, and you can stop them. The chat is only kept in memory: it is gone when the app is closed or you tap **New chat**.

### Settings

Tap the gear on the home screen to find the options of all features, in the tabs **AI**, **Messages** and **Media**.

## Install

Requires Android 15 or later.

1. Download the latest APK from the [download page](https://hypedmike.github.io/whatsapp-helper/) on your phone.
2. Open it and allow installation from that source if asked.

When you open the app, it checks for a newer version and offers to download and install it. The first time, Android asks you to allow installing apps from Dead utils. You can also install a newer APK over the existing app yourself.

## Set up

**Messages graveyard:** open it and turn on notification access when asked. If Android says the setting is restricted, open the app's page in Android settings, tap **⋮ > Allow restricted settings**, and try again.

**Media Visualizer:** tap **Choose directory** and select your WhatsApp media folder, usually `Android/media/com.whatsapp/WhatsApp/Media`.

This folder is also where voice messages for the graveyard are copied from, so choose it even if you don't use the Media Visualizer. The app only changes something in it when you delete hidden photos in the Media Cleaner.

**Audio to text:** in the Media Visualizer, tap **Audio to text** and choose a speech recognition model. It is downloaded once; after that it works offline.

| Model | Download | Languages |
| --- | --- | --- |
| English, Italian | 156 MB each | Only that one, but fast |
| Tiny | 104 MB | Many, with the most mistakes |
| Base | 161 MB | Many, enough to get the gist |
| Small | 375 MB | Many, with the fewest mistakes of these three |

You can download several and switch between them. You can change or delete the model there at any time, or choose **Off** to not use one.

**Media Cleaner and AI chat:** use one of these.

*Ollama*, which keeps your photos in your network: on your computer, install Ollama and download a model that can look at images, for example with `ollama pull gemma3`. By default, Ollama only accepts connections from the same computer: set the environment variable `OLLAMA_HOST=0.0.0.0`, restart Ollama, and allow port 11434 in the firewall. Only do this in a network you trust, because anyone in it can then use Ollama.

In the app, open the settings, enter the address of the computer, such as `192.168.1.10`, and tap **Find models**, choose one and save. On Android 17 or later, allow access to nearby devices when asked.

*Gemini*, which sends them to Google: create an API key in [Google AI Studio](https://aistudio.google.com/apikey). In the app, open the settings, tap **Gemini**, enter the key, tap **Find models**, choose one and save. Google limits how much you can use for free, so scanning many photos can take long or need a paid plan. When the limit per minute is reached, the scan waits and goes on.

*Claude*, which sends them to Anthropic: create an API key in the [Claude Console](https://platform.claude.com). A Claude subscription doesn't replace it, and Anthropic charges for what you use. In the app, open the settings, tap **Claude**, enter the key, tap **Find models**, choose one and save. Haiku models are the cheapest.

To scan several photos at once with Ollama, your computer needs enough memory; see `OLLAMA_NUM_PARALLEL` in [Ollama's FAQ](https://docs.ollama.com/faq).

## Limitations

- Only messages that appear in a notification can be saved. Muted chats, a chat you have open and hidden notification content can all lead to missing messages.
- Messages that arrived before you turned on notification access are saved only if their notification is still showing.
- Deletions are inferred from notification changes, so some may be missed or wrongly marked. The "message was deleted" text is recognised in English and Italian.
- Only the text of a message and voice messages are saved, not other attachments.
- A voice message is only saved if WhatsApp has downloaded it to the phone, and can't be played if it is deleted before it was copied or more than a day after it arrived.
- WhatsApp doesn't say which file belongs to which voice message, so they are matched by time and duration. If several arrive at once, they can be mixed up. They are recognised in English and Italian.
- WhatsApp Business is not supported.
- The Media Cleaner's AI makes mistakes, so check the photos before you delete them. It only looks at photos, not videos.
- Scanning only works while the app is open, and keeps the screen on. Scanned photos are remembered, so you can stop and continue later.

## Privacy

Android grants notification access for all apps, but this app ignores every notification that isn't from WhatsApp. Messages and voice messages are stored in the app's private storage and excluded from cloud backups. Uninstalling the app deletes them.

Audio is turned into text on the phone and is never uploaded. The app uses the internet to check GitHub for a newer version and download it, to download the speech recognition model from Hugging Face, and to reach the AI if you set one up.

The Media Cleaner sends a smaller copy of each photo, without its location, to the AI you set up, and nowhere else. Photos that are hidden from the gallery are only included if you turn that on. With Ollama, the connection isn't encrypted unless its address starts with `https://`. **Find models** leaves out Ollama's cloud models, because they would send your photos to the internet. The AI chat sends your messages to the same AI.

With Gemini, that is Google. Without a paid plan, [Google may use what you send](https://ai.google.dev/gemini-api/terms) to improve its products, and people may read it; the terms differ in some countries. The API key is stored in the app's private storage, excluded from cloud backups and only sent to Google.

With Claude, that is Anthropic; see its [privacy center](https://privacy.claude.com). The API key is stored in the same way and only sent to Anthropic.

The AI's estimates and the hashes of the photos are stored in the app, also after you delete a photo, and excluded from cloud backups.

## Development

Built with Kotlin, Jetpack Compose, Media3 and [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx), which runs the speech recognition models: [Kroko](https://huggingface.co/Banafo/Kroko-ASR) (CC BY-SA) for one language and [Whisper](https://github.com/openai/whisper) (MIT) for many. Open the project in Android Studio, or use the command line with the Android SDK installed:

```sh
./gradlew installDebug        # Build and install on a connected device
./gradlew testDebugUnitTest   # Run the unit tests
```

The code is in `app/src/main/java/com/hypedmike/whatsapphelper`, with one package per feature under `features/`.

## Download page

The [download page](https://hypedmike.github.io/whatsapp-helper/) is a React app in `website/`. It asks GitHub for the latest release when it is opened, so it doesn't have to be rebuilt for each release.

```sh
cd website
npm ci
npm run dev     # Serve it locally
npm run build   # Check the types and build it into dist/
```

Every push to `main` that changes `website/` runs the [website workflow](.github/workflows/website.yml), which builds the page and publishes it to GitHub Pages. In the repository settings, **Pages > Source** must be set to **GitHub Actions**.

## Releases

Every push to `main`, except those that only change the website, runs the [release workflow](.github/workflows/release.yml), which tests the app, builds a signed APK and publishes it as `v1.0.<run number>`.

It needs two repository secrets:

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | The signing keystore, encoded as base64. Its key alias must be `release`. |
| `KEYSTORE_PASSWORD` | The password of the keystore and its key. |

Keep a backup of the keystore: Android only installs updates signed with the same key.
