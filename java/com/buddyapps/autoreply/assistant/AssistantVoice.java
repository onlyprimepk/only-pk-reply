package com.buddyapps.autoreply.assistant;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;

import java.util.ArrayList;
import java.util.Locale;

/** Voice input (SpeechRecognizer) and voice output (TextToSpeech) for the AI assistant. */
public final class AssistantVoice {
    private static final String TAG = "OnlyPKVoice";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public interface ListenCallback {
        void onReady();
        void onPartial(String text);
        void onResult(String text);
        void onError(String message);
        /** Real microphone RMS level in dB from SpeechRecognizer (0..~15 typical). */
        default void onRms(float rmsdB) { }
    }

    public interface SpeakCallback {
        void onStart();
        void onDone();
    }

    private static AssistantVoice instance;

    public static synchronized AssistantVoice get(Context ctx) {
        if (instance == null) instance = new AssistantVoice(ctx.getApplicationContext());
        return instance;
    }

    private final Context ctx;
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private ListenCallback listenCb;
    private SpeakCallback speakCb;
    private Runnable readyTimeout;
    private String pendingSpeech = "";
    private static volatile float lastRms = 0f;
    private static volatile boolean listening = false;
    private static volatile boolean speaking = false;

    private AssistantVoice(Context c) {
        this.ctx = c;
    }

    /** Latest real mic level (0..1 normalized) while listening; 0 otherwise. */
    public static float lastLevel() {
        return listening ? Math.max(0f, Math.min(1f, lastRms / 12f)) : 0f;
    }

    public static boolean isListening() {
        return listening;
    }

    public static boolean isSpeaking() {
        return speaking;
    }

    public static boolean micPermissionGranted(Context ctx) {
        return PackageManager.PERMISSION_GRANTED ==
                ctx.checkCallingOrSelfPermission(android.Manifest.permission.RECORD_AUDIO);
    }

    public void listen(final String localeTag, final ListenCallback cb) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (!micPermissionGranted(ctx)) {
                    if (cb != null) cb.onError("Microphone permission nahi hai — Settings > Permissions se RECORD_AUDIO allow karein.");
                    return;
                }
                if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
                    if (cb != null) cb.onError("Is device par speech recognition available nahi hai.");
                    return;
                }
                stopListening();
                listenCb = cb;
                final boolean[] readyFired = {false};
                readyTimeout = new Runnable() {
                    @Override public void run() {
                        if (readyFired[0] || listenCb != cb) return;
                        ListenCallback failed = listenCb;
                        listenCb = null;
                        listening = false;
                        lastRms = 0f;
                        try { if (recognizer != null) recognizer.destroy(); } catch (Throwable ignored) { }
                        recognizer = null;
                        AssistantBus.state("error");
                        if (failed != null) failed.onError("Mic start timeout — speech engine ready nahi hua. Dobara TALK dabayein.");
                    }
                };
                MAIN.postDelayed(readyTimeout, 6000);
                try {
                    recognizer = SpeechRecognizer.createSpeechRecognizer(ctx);
                    recognizer.setRecognitionListener(new RecognitionListener() {
                        @Override public void onReadyForSpeech(Bundle params) {
                            readyFired[0] = true;
                            if (readyTimeout != null) MAIN.removeCallbacks(readyTimeout);
                            listening = true;
                            lastRms = 0f;
                            AssistantBus.state("listening");
                            if (listenCb != null) listenCb.onReady();
                        }
                        @Override public void onBeginningOfSpeech() { }
                        @Override public void onRmsChanged(float rmsdB) {
                            lastRms = rmsdB;
                            if (listenCb != null) {
                                try { listenCb.onRms(rmsdB); } catch (Throwable ignored) { }
                            }
                            if (rmsdB > 4) AssistantBus.state("listening");
                        }
                        @Override public void onBufferReceived(byte[] buffer) { }
                        @Override public void onEndOfSpeech() {
                            listening = false;
                            lastRms = 0f;
                            AssistantBus.state("thinking");
                        }
                        @Override public void onError(int error) {
                            if (readyTimeout != null) MAIN.removeCallbacks(readyTimeout);
                            readyTimeout = null;
                            if (listenCb != cb) return;
                            listening = false;
                            lastRms = 0f;
                            String msg = "Aawaz samajh nahi aayi (" + error + "). Dobara try karein.";
                            if (error == SpeechRecognizer.ERROR_AUDIO) msg = "Mic audio nahi mila.";
                            else if (error == SpeechRecognizer.ERROR_NO_MATCH) msg = "Kuch sunai nahi diya.";
                            else if (error == SpeechRecognizer.ERROR_NETWORK) msg = "Speech recognition ke liye internet chahiye.";
                            listenCb = null;
                            AssistantBus.state("error");
                            if (cb != null) cb.onError(msg);
                        }
                        @Override public void onResults(Bundle results) {
                            if (readyTimeout != null) MAIN.removeCallbacks(readyTimeout);
                            readyTimeout = null;
                            ListenCallback c = listenCb;
                            listenCb = null;
                            listening = false;
                            lastRms = 0f;
                            ArrayList<String> list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                            String text = list == null || list.isEmpty() ? "" : list.get(0);
                            if (text.trim().isEmpty()) {
                                AssistantBus.state("error");
                                if (c != null) c.onError("Kuch samajh nahi aaya.");
                            } else {
                                if (c != null) c.onResult(text.trim());
                            }
                        }
                        @Override public void onPartialResults(Bundle partial) {
                            ArrayList<String> list = partial.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                            if (listenCb != null && list != null && !list.isEmpty()) listenCb.onPartial(list.get(list.size() - 1));
                        }
                        @Override public void onEvent(int eventType, Bundle params) { }
                    });
                    Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                    i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                    i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
                    i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
                    String lang = localeTag == null || localeTag.trim().isEmpty()
                            ? Locale.getDefault().toLanguageTag() : localeTag;
                    i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
                    i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang);
                    recognizer.startListening(i);
                } catch (Throwable t) {
                    Log.w(TAG, "listen failed", t);
                    if (readyTimeout != null) MAIN.removeCallbacks(readyTimeout);
                    readyTimeout = null;
                    listenCb = null;
                    listening = false;
                    lastRms = 0f;
                    AssistantBus.state("error");
                    if (cb != null) cb.onError("Voice start nahi ho paya: " + t.getMessage());
                }
            }
        });
    }

    public void stopListening() {
        if (Looper.myLooper() == Looper.getMainLooper()) stopListeningNow();
        else MAIN.post(new Runnable() {
            @Override public void run() { stopListeningNow(); }
        });
    }

    private void stopListeningNow() {
        listenCb = null;
        listening = false;
        lastRms = 0f;
        if (readyTimeout != null) MAIN.removeCallbacks(readyTimeout);
        readyTimeout = null;
        try {
            if (recognizer != null) {
                recognizer.stopListening();
                recognizer.destroy();
            }
        } catch (Throwable ignored) {
        }
        recognizer = null;
    }

    public void speak(final String text, final String languagePref, final SpeakCallback cb) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (text == null || text.trim().isEmpty()) {
                    if (cb != null) cb.onDone();
                    return;
                }
                stopListening();
                speakCb = cb;
                pendingSpeech = text.trim();
                if (tts == null) {
                    tts = new TextToSpeech(ctx, new TextToSpeech.OnInitListener() {
                        @Override
                        public void onInit(int status) {
                            ttsReady = status == TextToSpeech.SUCCESS;
                            if (ttsReady) {
                                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                                    @Override public void onStart(String u) {
                                        speaking = true;
                                        AssistantBus.state("speaking");
                                        if (speakCb != null) MAIN.post(new Runnable() {
                                            @Override public void run() { speakCb.onStart(); }
                                        });
                                    }
                                    @Override public void onDone(String u) {
                                        finishSpeaking();
                                    }
                                    @Override public void onError(String u) {
                                        AssistantBus.state("error");
                                        finishSpeaking();
                                    }
                                });
                                if (speakCb != null) deliverSpeech(languagePref);
                            } else {
                                String msg = "Text-to-speech available nahi hai.";
                                SpeakCallback c = speakCb;
                                speakCb = null;
                                AssistantBus.state("error");
                                if (c != null) c.onDone();
                                AssistantBus.log(msg);
                            }
                        }
                    });
                } else if (ttsReady) {
                    deliverSpeech(languagePref);
                } else {
                    AssistantBus.log("TTS ready nahi hai");
                    if (cb != null) cb.onDone();
                }
            }
        });
    }

    private void deliverSpeech(String languagePref) {
        if (tts == null || !ttsReady) return;
        Locale loc = localeForPref(languagePref, pendingSpeech);
        int r = tts.setLanguage(loc);
        if (r == TextToSpeech.LANG_NOT_SUPPORTED || r == TextToSpeech.LANG_MISSING_DATA) {
            // Bhojpuri/Hinglish/etc fallback
            if (languagePref != null && (languagePref.contains("Hindi") || languagePref.contains("Bhojpuri") || languagePref.contains("Hinglish"))) {
                r = tts.setLanguage(new Locale("hi", "IN"));
            }
            if (r == TextToSpeech.LANG_NOT_SUPPORTED || r == TextToSpeech.LANG_MISSING_DATA) {
                tts.setLanguage(Locale.ENGLISH);
            }
        }
        tts.setSpeechRate(0.98f);
        Bundle params = new Bundle();
        params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "onlypk_voice");
        String say = pendingSpeech.length() > 700 ? pendingSpeech.substring(0, 700) : pendingSpeech;
        int res = tts.speak(say, TextToSpeech.QUEUE_FLUSH, params, "onlypk_voice");
        if (res != TextToSpeech.SUCCESS) {
            finishSpeaking();
        }
    }

    static Locale localeForPref(String languagePref, String text) {
        String p = languagePref == null ? "Automatic" : languagePref;
        if ("Hindi".equals(p) || "Bhojpuri".equals(p) || "Hinglish".equals(p)) return new Locale("hi", "IN");
        if ("Nepali".equals(p)) return new Locale("ne", "NP");
        if ("English".equals(p)) return new Locale("en", "IN");
        if ("Bengali".equals(p)) return new Locale("bn", "IN");
        if ("Urdu".equals(p)) return new Locale("ur", "IN");
        if ("Punjabi".equals(p)) return new Locale("pa", "IN");
        if ("Marathi".equals(p)) return new Locale("mr", "IN");
        if ("Gujarati".equals(p)) return new Locale("gu", "IN");
        if ("Tamil".equals(p)) return new Locale("ta", "IN");
        if ("Telugu".equals(p)) return new Locale("te", "IN");
        if ("Spanish".equals(p)) return new Locale("es", "ES");
        if ("French".equals(p)) return new Locale("fr", "FR");
        if ("German".equals(p)) return new Locale("de", "DE");
        if ("Japanese".equals(p)) return new Locale("ja", "JP");
        if ("Korean".equals(p)) return new Locale("ko", "KR");
        if ("Chinese".equals(p)) return Locale.SIMPLIFIED_CHINESE;
        // Automatic: detect Devanagari -> hi-IN else English
        if (text != null) {
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c >= 0x0900 && c <= 0x097F) return new Locale("hi", "IN");
            }
        }
        return new Locale("en", "IN");
    }

    private void finishSpeaking() {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                SpeakCallback c = speakCb;
                speakCb = null;
                boolean wasSpeaking = speaking;
                speaking = false;
                if (wasSpeaking && !listening) AssistantBus.state("idle");
                if (c != null) c.onDone();
            }
        });
    }

    public void stopSpeaking() {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                try {
                    if (tts != null) tts.stop();
                } catch (Throwable ignored) {
                }
                finishSpeaking();
            }
        });
    }

    public void shutdown() {
        stopListening();
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                try {
                    if (tts != null) {
                        tts.stop();
                        tts.shutdown();
                    }
                } catch (Throwable ignored) {
                }
                tts = null;
                ttsReady = false;
            }
        });
    }
}
