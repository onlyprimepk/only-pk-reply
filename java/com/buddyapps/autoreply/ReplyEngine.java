package com.buddyapps.autoreply;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Language detection + safe busy-reply templates. Pure Java, no Android deps. */
public final class ReplyEngine {
    private ReplyEngine() {}

    public static final String[] TARGET_PACKAGES = {
            "com.whatsapp", "com.whatsapp.w4b",
            "com.facebook.orca", "com.facebook.mlite",
            "com.facebook.katana", "com.facebook.lite",
            "com.instagram.android", "com.instagram.barcelona",
            "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
            "com.facebook.aura",
            "org.telegram.messenger", "org.telegram.messenger.web",
            "com.samsung.android.messaging", "com.google.android.apps.messaging",
            "com.android.mms", "com.samsung.android.mms"
    };

    private static final Set<String> TARGETS = new HashSet<String>(Arrays.asList(TARGET_PACKAGES));

    /** App groups shown as per-app ON/OFF switches. Order matches APP_LABELS. */
    public static final String[] APP_KEYS = {
            "whatsapp", "telegram", "messenger", "facebook", "instagram", "threads", "tiktok", "muse", "sms"
    };
    public static final String[] APP_LABELS = {
            "WhatsApp", "Telegram", "Messenger", "Facebook", "Instagram", "Threads", "TikTok", "Muse", "SMS"
    };
    public static final String[] APP_NOTES = {
            "WhatsApp aur WhatsApp Business",
            "Telegram (notification + direct reply)",
            "Messenger aur Messenger Lite",
            "Facebook aur Facebook Lite",
            "Instagram DMs",
            "Threads",
            "TikTok",
            "Muse",
            "Samsung / Google / AOSP Messages"
    };

    public static boolean isTargetPackage(String pkg) {
        return pkg != null && TARGETS.contains(pkg);
    }

    /** Maps any supported package to its switch group key ("whatsapp", "sms", ...). */
    public static String appKey(String pkg) {
        if (pkg == null) return "";
        switch (pkg) {
            case "com.whatsapp":
            case "com.whatsapp.w4b": return "whatsapp";
            case "org.telegram.messenger":
            case "org.telegram.messenger.web": return "telegram";
            case "com.facebook.orca":
            case "com.facebook.mlite": return "messenger";
            case "com.facebook.katana":
            case "com.facebook.lite": return "facebook";
            case "com.instagram.android": return "instagram";
            case "com.instagram.barcelona": return "threads";
            case "com.zhiliaoapp.musically":
            case "com.ss.android.ugc.trill": return "tiktok";
            case "com.facebook.aura": return "muse";
            case "com.samsung.android.messaging":
            case "com.google.android.apps.messaging":
            case "com.android.mms":
            case "com.samsung.android.mms": return "sms";
            default: return "";
        }
    }

    public static String appKeyLabel(String key) {
        for (int i = 0; i < APP_KEYS.length; i++) {
            if (APP_KEYS[i].equals(key)) return APP_LABELS[i];
        }
        return key == null ? "" : key;
    }

    public static String appLabel(String pkg) {
        if (pkg == null) return "App";
        switch (pkg) {
            case "com.whatsapp": return "WhatsApp";
            case "com.whatsapp.w4b": return "WhatsApp Business";
            case "org.telegram.messenger":
            case "org.telegram.messenger.web": return "Telegram";
            case "com.facebook.orca": return "Messenger";
            case "com.facebook.mlite": return "Messenger Lite";
            case "com.facebook.katana": return "Facebook";
            case "com.facebook.lite": return "Facebook Lite";
            case "com.instagram.android": return "Instagram";
            case "com.instagram.barcelona": return "Threads";
            case "com.zhiliaoapp.musically": return "TikTok";
            case "com.ss.android.ugc.trill": return "TikTok";
            case "com.facebook.aura": return "Muse";
            case "com.samsung.android.messaging":
            case "com.samsung.android.mms":
            case "com.google.android.apps.messaging":
            case "com.android.mms": return "SMS";
            default: return "App";
        }
    }

    /** Cleans an AI reply for sending: strips quotes/markdown and caps length on a word boundary. */
    public static String normalizeReply(String raw, int maxChars) {
        if (raw == null) return "";
        String t = raw.replace("\r", " ").replace("\n", " ").replace("**", "").replace("__", "").replace("`", "").trim();
        // strip common prefixes some models add
        if (t.regionMatches(true, 0, "Reply:", 0, 6)) t = t.substring(6).trim();
        if (t.regionMatches(true, 0, "Jawab:", 0, 6)) t = t.substring(6).trim();
        // strip wrapping quotes repeatedly
        for (int i = 0; i < 2 && t.length() >= 2; i++) {
            char a = t.charAt(0), b = t.charAt(t.length() - 1);
            boolean qa = a == '"' || a == '\'' || a == '“' || a == '‘' || a == '«';
            boolean qb = b == '"' || b == '\'' || b == '”' || b == '’' || b == '»';
            if (qa && qb) t = t.substring(1, t.length() - 1).trim();
            else break;
        }
        t = t.replaceAll("[ \\t]{2,}", " ").trim();
        int limit = maxChars > 0 ? maxChars : 300;
        if (t.length() > limit) {
            String cut = t.substring(0, Math.max(1, limit - 1));
            int sp = cut.lastIndexOf(' ');
            if (sp > limit / 2) cut = cut.substring(0, sp);
            t = cut.trim() + "…";
        }
        return t;
    }

    private static final Set<String> HINGLISH = set(
            "hai", "hoon", "hun", "hoo", "hu", "kya", "kyun", "kyu", "karo", "karna", "kar",
            "kro", "kr", "raha", "rahi", "rahe", "rha", "rhi", "rhe", "nahi", "nai", "nhi",
            "mujhe", "tujhe", "aap", "tum", "bhai", "yaar", "accha", "acha", "theek", "thik",
            "batao", "bata", "chahiye", "abhi", "baad", "gaya", "gayi", "gaye", "suno", "dekho",
            "chalo", "bhejo", "bhej", "milte", "baat", "dost", "paisa", "kitna", "kitne", "kaise",
            "kahan", "kab", "aaj", "kal", "subah", "raat", "khana", "pani", "ghar", "matlab",
            "samajh", "samjha", "samjhi", "mera", "meri", "tumhara", "tumhari", "hamara",
            "hamari", "wala", "wali", "bahut", "bohot", "thoda", "thodi", "zyada", "phir", "fir",
            "agar", "toh", "sath", "saath", "bina", "lagta", "lagti", "dena", "de", "le", "lo",
            "jao", "aao", "mein", "kuch", "sab", "bhi", "apna", "apni", "unka", "unki", "inka",
            "uska", "iski", "waise", "wese", "kaisa", "kaisi", "kitab", "padhai", "exam", "office",
            "kaam", "time", "milna", "aana", "jaana", "bataiye", "bataye", "suniye", "dijiye",
            "kijiye", "kriye", "hogi", "hoga", "hoge", "hain", "tha", "thi"
    );

    private static final Set<String> BHOJPURI_ROMAN = set(
            "hamra", "tohra", "aapan", "apna", "kailhe", "kalhi", "bani", "kare", "karela",
            "sunu", "gawan", "khatir", "lagela", "jaala", "aala", "diha", "lela", "marla",
            "karse", "kahi", "bhola", "bhor", "chhor", "hamre", "tohre", "kuchhu", "kayi"
    );

    private static final Set<String> NEPALI_ROMAN = set(
            "cha", "chu", "chha", "chhu", "hoina", "hola", "hunna", "garne", "garchu", "garnu",
            "kasto", "kahile", "kasari", "timi", "tapai", "malai", "timilai", "aaja", "bholi",
            "dhanyabad", "namaste", "hajur", "hajur", "ramro", "sakchu", "parcha", "bhayo",
            "bhayena", "jaau", "dinus", "lagyo", "lagnu", "timro", "hamro", "huncha", "hudaina",
            "gareko", "bhaeko", "aaeko", "kina", "matra", "dherai", "thorai", "ahile", "pachi",
            "bihana", "beluka", "garna", "baschu", "aunchu", "janchu", "sathi", "daju", "bahini",
            "garcha", "garchan", "gare", "gareu", "garnuhos", "bhan", "bhana", "bhanus",
            "suna", "sunus", "hera", "herus", "bujhe", "bujhina", "thaha", "ramrari", "bistari",
            "chhaina", "chaina", "chhan", "chhau", "hau", "haina"
    );

    private static final Set<String> ENGLISH = set(
            "the", "you", "are", "is", "am", "was", "were", "what", "why", "how", "when", "where",
            "who", "please", "pls", "plz", "can", "could", "would", "will", "should", "have",
            "has", "had", "this", "that", "these", "those", "and", "but", "for", "with", "from",
            "your", "my", "our", "their", "there", "here", "just", "now", "later", "today",
            "tomorrow", "thanks", "thank", "sorry", "hello", "hey", "hi", "ok", "okay", "sure",
            "yes", "no", "not", "need", "want", "tell", "send", "call", "come", "going", "done",
            "good", "great", "fine", "busy", "free", "time", "meet", "waiting", "message", "msg",
            "reply", "talk", "speak", "know", "think", "feel", "see", "look", "give", "take",
            "get", "make", "let", "about", "because", "if", "then", "than", "so", "too", "very",
            "much", "many", "some", "any", "all", "one", "two", "really", "actually", "maybe",
            "probably", "definitely", "right", "wrong", "true", "false", "work", "home", "family",
            "friend", "brother", "sister", "morning", "evening", "night", "dear", "sir", "madam",
            "available", "call", "text", "ping", "check", "update", "question", "answer", "help",
            "please", "wait", "minute", "hours", "day", "week", "tomorrow", "meeting", "class"
    );

    private static final Set<String> SPANISH = set(
            "hola", "gracias", "como", "estas", "esta", "que", "por", "favor", "bien", "bueno",
            "buena", "manana", "donde", "cuando", "porque", "tengo", "puedes", "quiero", "necesito",
            "estoy", "ocupado", "ocupada", "luego", "saludos", "amigo", "amiga", "hermano",
            "hermana", "hablas", "disculpa", "perdon", "buenos", "buenas", "tardes", "noches",
            "dias", "hoy", "ahora", "hasta", "vale", "muy", "mas", "pero", "tambien", "cuenta",
            "dinero", "casa", "trabajo", "familia", "espera", "mensaje", "responde", "contesta",
            "saludo", "noche", "tarde", "dia", "soy", "eres", "tienes", "puedo", "hacer", "vamos"
    );

    private static final Set<String> FRENCH = set(
            "bonjour", "salut", "merci", "comment", "ca", "va", "bien", "vous", "je", "suis",
            "pas", "avec", "pour", "quoi", "quand", "ou", "besoin", "peux", "peut", "stp", "svp",
            "occupe", "plus", "tard", "oui", "non", "tres", "beaucoup", "bonsoir", "bonne",
            "journee", "nuit", "aujourdhui", "demain", "maintenant", "attends", "reponds",
            "message", "appelle", "maison", "travail", "famille", "ami", "amie", "frere", "soeur",
            "cest", "daccord", "qui", "pourquoi", "combien", "quel", "quelle", "votre", "ton",
            "mon", "ma", "mes", "vos", "nos", "leur", "leurs", "merci", "desole", "stp", "svp"
    );

    private static final Set<String> PORTUGUESE = set(
            "ola", "obrigado", "obrigada", "como", "voce", "nao", "estou", "ocupado", "ocupada",
            "depois", "tudo", "bem", "bom", "boa", "dia", "tarde", "noite", "preciso", "pode",
            "favor", "oi", "mensagem", "responde", "fala", "falar", "casa", "trabalho", "familia",
            "amigo", "amiga", "irmao", "irma", "hoje", "amanha", "agora", "espera", "sim", "muito",
            "mais", "mas", "tambem", "porque", "quando", "onde", "quanto", "qual", "seu", "sua",
            "meu", "minha", "teu", "tua", "desculpa", "beleza", "tranquilo", "pode", "falar"
    );

    private static final Set<String> INDONESIAN = set(
            "halo", "hai", "terima", "kasih", "apa", "kabar", "saya", "aku", "kamu", "anda",
            "tidak", "gak", "nggak", "sedang", "sibuk", "nanti", "balas", "bisa", "tolong", "mau",
            "sudah", "belum", "iya", "ya", "ok", "maaf", "dimana", "mana", "kapan", "kenapa",
            "bagaimana", "siapa", "rumah", "kerja", "keluarga", "teman", "pesan", "besok", "hari",
            "ini", "sekarang", "tunggu", "sebentar", "makasih", "banget", "sekali", "dulu", "deh"
    );

    private static final Set<String> URDU_WORDS = set(
            "ہے", "میں", "آپ", "کا", "کی", "کے", "نہیں", "ہوں", "کرو", "کیا", "کیسے", "کب",
            "آج", "کل", "بھائی", "یار", "ٹھیک", "ابھی", "بعد", "جواب", "دو", "کہاں", "کیوں",
            "مصروف", "تھوڑی", "دیر", "کرتا", "کرتی", "ہوں"
    );

    private static final String[] SENSITIVE = {
            "otp", "one-time", "one time password", "verification code", "login code",
            "security code", "password", "passcode", "cvv", "atm pin", "upi pin", "bank account",
            "account number", "ifsc", "esewa", "khalti", "paytm", "google pay", "gpay", "phonepe",
            "paypal", "bitcoin", "usdt", "crypto wallet", "seed phrase", "emergency", "accident",
            "hospital", "ambulance", "police", "urgent help", "help me urgent", "बचाओ",
            "आपातकाल", "ओटीपी", "पासवर्ड", "वेरिफिकेशन कोड", "बैंक", "खाता संख्या", "भुगतान",
            "पैसे भेज", "पैसे ट्रांसफर", "इमरजेंसी", "अस्पताल", "दुर्घटना", "एटीएम", "सीवीवी",
            "यूपीआई", "ईसेवा", "खल्ती", "पेटीएम", "ओटीपी भेज", "पैसा", "रुपैया", "रुपये",
            "उधार", "लोन", "loan", "credit card", "debit card", "pin भेज", "otp bhej",
            "otp bata", "otp send", "paise", "paisa", "rupaye", "rupees", "balance", "refund",
            "gift card", "crypto", "account me bhej", "account mein bhej", "transfer kar"
    };

    public static boolean isSensitive(String text) {
        if (text == null) return false;
        String lower = text.toLowerCase(Locale.ROOT);
        for (String s : SENSITIVE) {
            if (lower.contains(s)) return true;
        }
        return false;
    }

    private static Set<String> set(String... words) {
        return new HashSet<String>(Arrays.asList(words));
    }

    private static boolean hasRange(String s, int start, int end) {
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            if (cp >= start && cp <= end) return true;
            i += Character.charCount(cp);
        }
        return false;
    }

    private static int countWords(String s, int start, int end) {
        int n = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            if (cp >= start && cp <= end) n++;
            i += Character.charCount(cp);
        }
        return n;
    }

    public static String detectLanguage(String rawText, String sender) {
        String text = rawText == null ? "" : rawText.trim();
        String combined = text + " " + (sender == null ? "" : sender);
        if (combined.trim().isEmpty()) return "english";

        if (hasRange(combined, 0x0900, 0x097F)) {
            int ne = countAny(combined, NEPALI_DEVANAGARI);
            int hi = countAny(combined, HINDI_DEVANAGARI);
            if (ne > hi) return "nepali";
            return "hindi";
        }
        if (hasRange(combined, 0x0980, 0x09FF)) return "bengali";
        if (hasRange(combined, 0x0A00, 0x0A7F)) return "punjabi";
        if (hasRange(combined, 0x0A80, 0x0AFF)) return "gujarati";
        if (hasRange(combined, 0x0B80, 0x0BFF)) return "tamil";
        if (hasRange(combined, 0x0C00, 0x0C7F)) return "telugu";
        if (hasRange(combined, 0x0C80, 0x0CFF)) return "kannada";
        if (hasRange(combined, 0x0D00, 0x0D7F)) return "malayalam";
        if (hasRange(combined, 0x0600, 0x06FF)) {
            for (String w : URDU_WORDS) {
                if (combined.contains(w)) return "urdu";
            }
            return "arabic";
        }
        if (hasRange(combined, 0x0400, 0x04FF)) return "russian";
        if (hasRange(combined, 0x3040, 0x30FF) || hasRange(combined, 0x4E00, 0x9FFF)) return "chinese";
        if (hasRange(combined, 0xAC00, 0xD7AF)) return "korean";
        if (hasRange(combined, 0x0E00, 0x0E7F)) return "thai";

        String lower = combined.toLowerCase(Locale.ROOT);
        String[] words = lower.split("[^\\p{L}]+");
        int hi = 0, ne = 0, bh = 0, en = 0, es = 0, fr = 0, pt = 0, id = 0;
        for (String w : words) {
            if (w.isEmpty()) continue;
            if (HINGLISH.contains(w)) hi++;
            if (NEPALI_ROMAN.contains(w)) ne++;
            if (BHOJPURI_ROMAN.contains(w)) bh++;
            if (ENGLISH.contains(w)) en++;
            if (SPANISH.contains(w)) es++;
            if (FRENCH.contains(w)) fr++;
            if (PORTUGUESE.contains(w)) pt++;
            if (INDONESIAN.contains(w)) id++;
        }
        // Bhojpuri / Roman Nepali / Hinglish share some words; pick only when clearly ahead.
        if (bh >= 2 && bh >= ne && bh >= hi) return "bhojpuri";
        if (ne >= 2 && ne >= hi) return "nepali_roman";
        if (hi >= 1 && hi >= en) return "hinglish";
        if (es >= 2 && es >= en && es >= fr && es >= pt) return "spanish";
        if (fr >= 2 && fr >= en && fr >= es && fr >= pt) return "french";
        if (pt >= 2 && pt >= en && pt >= es && pt >= fr) return "portuguese";
        if (id >= 2 && id >= en) return "indonesian";
        return "english";
    }

    public static String replyFor(String lang) {
        return replyFor(lang, 0);
    }

    /** Busy templates; variant 1 gives a second wording so template replies do not repeat word-for-word. */
    public static String replyFor(String lang, int variant) {
        String l = lang == null ? "english" : lang;
        if (variant == 1) {
            switch (l) {
                case "hinglish": return "Thoda kaam me hoon, baad me baat karte hain 👍";
                case "hindi": return "थोड़े काम में हूँ, बाद में बात करते हैं 👍";
                case "nepali": return "अलिअलि काममा छु, पछि कुरा गरौंला 👍";
                case "nepali_roman": return "Ali ali kaam ma chu, pachi kura garla 👍";
                case "bhojpuri": return "Thoda kaam me bani, baad me baat karela 👍";
                case "spanish": return "Estoy un poco ocupado, hablamos luego 👍";
                case "french": return "Je suis un peu occupé, on se parle plus tard 👍";
                case "portuguese": return "Estou um pouco ocupado, falamos depois 👍";
                case "indonesian": return "Aku lagi agak sibuk, nanti kita ngobrol lagi ya 👍";
                default: return "I'm a bit busy right now, let's talk later 👍";
            }
        }
        switch (l) {
            case "hinglish": return "Abhi main busy hoon, thodi der me reply karta hoon 🙏";
            case "hindi": return "मैं अभी व्यस्त हूँ, थोड़ी देर में जवाब देता हूँ 🙏";
            case "nepali": return "म अहिले व्यस्त छु, केही बेरमा जवाफ दिन्छु 🙏";
            case "nepali_roman": return "Ma ahile busy chu, kehi ber ma reply garchu 🙏";
            case "bhojpuri": return "Abhi kaam me hoon, thodi der baad reply karla 🙏";
            case "bengali": return "আমি এখন ব্যস্ত আছি, একটু পরে উত্তর দিচ্ছি 🙏";
            case "punjabi": return "ਮੈਂ ਹੁਣੇ ਬਿਜ਼ੀ ਹਾਂ, ਥੋੜ੍ਹੀ ਦੇਰ ਵਿੱਚ ਜਵਾਬ ਦਿਆਂਗਾ 🙏";
            case "gujarati": return "હું અત્યારે વ્યસ્ત છું, થોડી વારમાં જવાબ આપીશ 🙏";
            case "tamil": return "நான் இப்போது பிஸியாக இருக்கிறேன், சிறிது நேரத்தில் பதிலளிக்கிறேன் 🙏";
            case "telugu": return "నేను ఇప్పుడు బిజీగా ఉన్నాను, కాసేపట్లో రిప్లై ఇస్తాను 🙏";
            case "kannada": return "ನಾನು ಈಗ ಬಿಜಿಯಾಗಿದ್ದೇನೆ, ಸ್ವಲ್ಪ ಹೊತ್ತಿನಲ್ಲಿ ಉತ್ತರಿಸುತ್ತೇನೆ 🙏";
            case "malayalam": return "ഞാൻ ഇപ്പോൾ തിരക്കിലാണ്, കുറച്ച് കഴിഞ്ഞ് മറുപടി നൽകാം 🙏";
            case "urdu": return "میں ابھی مصروف ہوں، تھوڑی دیر میں جواب دیتا ہوں 🙏";
            case "arabic": return "أنا مشغول الآن، سأرد عليك بعد قليل 🙏";
            case "russian": return "Я сейчас занят, отвечу чуть позже 🙏";
            case "spanish": return "Estoy ocupado ahora, te respondo en un rato 🙏";
            case "french": return "Je suis occupé en ce moment, je te réponds dans un peu 🙏";
            case "portuguese": return "Estou ocupado agora, respondo em instantes 🙏";
            case "indonesian": return "Aku sedang sibuk sekarang, nanti aku balas ya 🙏";
            case "chinese": return "我现在有点忙，稍后回复你 🙏";
            case "japanese": return "今ちょっと忙しいので、後で返信しますね 🙏";
            case "korean": return "지금 좀 바빠서 이따가 답장할게요 🙏";
            case "thai": return "ตอนนี้กำลังยุ่งอยู่ เดี๋ยวจะตอบกลับนะ 🙏";
            default: return "I'm busy right now, I'll reply in a little while 🙏";
        }
    }

    public static String languageLabel(String lang) {
        if (lang == null) return "English";
        switch (lang) {
            case "hinglish": return "Hinglish";
            case "hindi": return "Hindi";
            case "nepali": return "Nepali";
            case "nepali_roman": return "Nepali (Roman)";
            case "bhojpuri": return "Bhojpuri";
            case "bengali": return "Bengali";
            case "punjabi": return "Punjabi";
            case "gujarati": return "Gujarati";
            case "tamil": return "Tamil";
            case "telugu": return "Telugu";
            case "kannada": return "Kannada";
            case "malayalam": return "Malayalam";
            case "urdu": return "Urdu";
            case "arabic": return "Arabic";
            case "russian": return "Russian";
            case "spanish": return "Spanish";
            case "french": return "French";
            case "portuguese": return "Portuguese";
            case "indonesian": return "Indonesian";
            case "chinese": return "Chinese";
            case "japanese": return "Japanese";
            case "korean": return "Korean";
            case "thai": return "Thai";
            default: return "English";
        }
    }

    // Distinctive Devanagari markers (substring matching). Shared words are left out so ties
    // like "नमस्ते, कस्तो छ?" are decided by the language-specific words, not by "नमस्ते".
    private static final String[] NEPALI_DEVANAGARI = {
            "छ", "छु", "छौ", "छन्", "हुन्छ", "गर्न", "गर्छ", "गर्छु", "भयो", "हैन", "लाई", "बाट",
            "तपाईं", "तिमी", "मलाई", "तिमीलाई", "भोलि", "दाजु", "दिदी", "बहिनी",
            "पठाउनु", "भन्नु", "किन", "कहिले", "कसरी", "राम्रो", "सक्छु", "पर्छ",
            "अहिले", "पछि", "साथी", "हजुर", "हजूर", "गरेको", "भएको", "आएको", "खोजेको",
            "कस्तो", "कसो", "गर", "होइन", "होला", "हुन", "आयो", "जाऊ", "आऊ", "हेर", "सुन", "भन",
            "दिनु", "लाग्यो", "मेरो", "तिम्रो", "हाम्रो",
            "बेर", "बेरमा", "केही", "धेरै", "थोरै", "बिहान", "बेलुका", "राति"
    };

    private static final String[] HINDI_DEVANAGARI = {
            "है", "हूँ", "हूं", "हैं", "हो", "था", "थी", "थे", "कर", "करो", "करना", "रहा", "रही",
            "रहे", "मैं", "तुम", "आप", "क्या", "क्यों", "कैसे", "कब",
            "भाई", "बहन", "बात", "ठीक", "अभी", "बाद", "में", "का",
            "की", "के", "को", "से", "ने", "गया", "गई", "बताओ", "सुनो", "देखो", "चलो",
            "कृपया", "मदद", "जी", "हाँ", "नहीं", "कुछ", "बहुत", "थोड़ा", "अच्छा", "समझ", "मतलब",
            "भेज", "दो", "लो", "जाओ", "आओ", "मेरा", "मेरी", "तुम्हारा", "तुम्हारी", "हमारा",
            "मिल", "जवाब", "रिप्लाई", "बिजी", "व्यस्त"
    };

    private static int countAny(String text, String[] markers) {
        int score = 0;
        for (String m : markers) {
            int idx = 0;
            while ((idx = text.indexOf(m, idx)) >= 0) {
                score += m.length();
                idx += m.length();
            }
        }
        return score;
    }
}
