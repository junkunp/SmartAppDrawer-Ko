package com.zhao.appdrawer;

import java.nio.charset.Charset;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Zero-dependency Chinese Pinyin & Korean choseong (초성) initials helper.
 * On Android 10+ (API 29+) uses android.icu.text.Transliterator("Han-Latin; Latin-ASCII") via reflection
 * so the same class runs cleanly on older Android versions AND inside plain JVM unit tests.
 * Always falls back to a GB2312 Level-1 boundary table + polyphone overrides for initials.
 */
public final class PinyinHelper {
    private static final Charset GBK;
    private static final Object ICU_TRANSLITERATOR;
    private static final java.lang.reflect.Method ICU_TRANSLITERATE_METHOD;

    // GB2312 Level-1 code point boundary table (23 letters, I/U/V excluded)
    private static final int[] SEC_POS = {
            1601, 1637, 1833, 2078, 2274, 2302, 2433, 2594, 2787, 3106,
            3212, 3472, 3635, 3722, 3730, 3858, 4027, 4086, 4390, 4558,
            4684, 4925, 5249, 5590
    };
    private static final char[] FIRST_LETTER = {
            'a', 'b', 'c', 'd', 'e', 'f', 'g', 'h', 'j', 'k',
            'l', 'm', 'n', 'o', 'p', 'q', 'r', 's', 't', 'w',
            'x', 'y', 'z'
    };

    // Common app-name characters & polyphones for reliable full-pinyin fallback and accurate initials
    private static final Map<Character, String> CHAR_OVERRIDES = new HashMap<>();

    static {
        Charset gbk = null;
        try {
            gbk = Charset.forName("GBK");
        } catch (Throwable ignored) {}
        GBK = gbk;

        Object trans = null;
        java.lang.reflect.Method m = null;
        try {
            Class<?> cls = Class.forName("android.icu.text.Transliterator");
            java.lang.reflect.Method getInst = cls.getMethod("getInstance", String.class);
            trans = getInst.invoke(null, "Han-Latin; Latin-ASCII");
            m = cls.getMethod("transliterate", String.class);
        } catch (Throwable ignored) {}
        ICU_TRANSLITERATOR = trans;
        ICU_TRANSLITERATE_METHOD = m;

        // High-frequency Chinese app name characters (and polyphone corrections)
        String[] dict = {
                "微:wei", "信:xin", "支:zhi", "付:fu", "宝:bao", "淘:tao", "京:jing", "东:dong",
                "拼:pin", "多:duo", "美:mei", "团:tuan", "饿:e", "了:le", "么:me", "抖:dou",
                "音:yin", "快:kuai", "手:shou", "哔:bi", "哩:li", "腾:teng", "讯:xun", "视:shi",
                "频:pin", "爱:ai", "奇:qi", "艺:yi", "优:you", "酷:ku", "网:wang", "易:yi",
                "云:yun", "乐:yue", "高:gao", "德:de", "地:di", "图:tu", "百:bai", "度:du",
                "滴:di", "携:xie", "程:cheng", "去:qu", "哪:na", "儿:er", "飞:fei", "猪:zhu",
                "书:shu", "钉:ding", "银:yin", "行:hang", "工:gong", "商:shang", "建:jian",
                "设:she", "农:nong", "业:ye", "中:zhong", "国:guo", "招:zhao", "交:jiao",
                "通:tong", "邮:you", "储:chu", "平:ping", "安:an", "证:zheng", "券:quan",
                "重:chong", "庆:qing", "长:chang", "城:cheng", "电:dian", "话:hua", "短:duan",
                "相:xiang", "机:ji", "册:ce", "库:ku", "置:zhi", "日:ri", "历:li", "天:tian",
                "气:qi", "计:ji", "算:suan", "器:qi", "文:wen", "件:jian", "管:guan", "理:li",
                "录:lu", "备:bei", "忘:wang", "便:bian", "签:qian", "浏:liu", "览:lan",
                "应:ying", "用:yong", "店:dian", "软:ruan", "小:xiao", "红:hong", "微:wei",
                "博:bo", "知:zhi", "乎:hu", "贴:tie", "吧:ba", "豆:dou", "瓣:ban", "闲:xian",
                "鱼:yu", "得:de", "物:wu", "盒:he", "马:ma", "顺:shun", "丰:feng", "菜:cai",
                "鸟:niao", "剪:jian", "映:ying", "秀:xiu", "醒:xing", "轻:qing", "颜:yan",
                "王:wang", "者:zhe", "荣:rong", "耀:yao", "原:yuan", "神:shen", "和:he",
                "精:jing", "英:ying", "明:ming", "方:fang", "舟:zhou", "崩:beng", "坏:huai",
                "包:bao", "义:yi", "心:xin", "言:yan", "智:zhi", "谱:pu", "元:yuan",
                "学:xue", "习:xi", "强:qiang", "会:hui", "议:yi", "扫:sao", "描:miao",
                "全:quan", "能:neng", "闪:shan", "大:da", "众:zhong", "点:dian", "评:ping",
                "闹:nao", "钟:zhong", "时:shi", "秒:miao", "表:biao", "输:shu", "入:ru",
                "法:fa", "联:lian", "系:xi", "人:ren", "拨:bo", "号:hao", "主:zhu", "题:ti",
                "壁:bi", "纸:zhi", "家:jia", "安:an", "全:quan", "读:du", "说:shuo"
        };
        for (String pair : dict) {
            int sep = pair.indexOf(':');
            if (sep == 1) {
                CHAR_OVERRIDES.put(pair.charAt(0), pair.substring(2));
            }
        }
    }

    private PinyinHelper() {}

    public static final class Result {
        public final String full;     // concatenated lowercase ascii pinyin, spaces removed
        public final String initials; // first letter of each character/word

        public Result(String full, String initials) {
            this.full = full;
            this.initials = initials;
        }
    }

    public static Result convert(String input) {
        if (input == null || input.trim().isEmpty()) {
            return new Result("", "");
        }
        String src = input.trim();
        String icuFull = tryIcu(src);

        StringBuilder full = new StringBuilder(src.length() * 2);
        StringBuilder init = new StringBuilder(src.length());

        if (icuFull != null && !icuFull.isEmpty()) {
            // Normalize tone marks and handle character-level overrides for known polyphones
            String[] tokens = src.split("\\s+");
            for (String token : tokens) {
                if (token.isEmpty()) continue;
                boolean inAsciiWord = false;
                for (int i = 0; i < token.length(); i++) {
                    char c = token.charAt(i);
                    if (isHan(c)) {
                        inAsciiWord = false;
                        String ov = CHAR_OVERRIDES.get(c);
                        if (ov != null) {
                            full.append(ov);
                            init.append(ov.charAt(0));
                        } else {
                            String single = tryIcu(String.valueOf(c));
                            String cleaned = stripDiacritics(single);
                            if (!cleaned.isEmpty()) {
                                full.append(cleaned);
                                init.append(cleaned.charAt(0));
                            } else {
                                char gb = gbInitial(c);
                                if (gb != 0) {
                                    full.append(gb);
                                    init.append(gb);
                                }
                            }
                        }
                    } else if (isHangul(c)) {
                        inAsciiWord = false;
                        init.append(hangulInitial(c));
                    } else if (Character.isLetterOrDigit(c)) {
                        char lc = Character.toLowerCase(c);
                        full.append(lc);
                        if (!inAsciiWord) {
                            init.append(lc);
                            inAsciiWord = true;
                        }
                    } else {
                        inAsciiWord = false;
                    }
                }
            }
            return new Result(full.toString(), init.toString());
        }

        // Pure-JVM / Android 8-9 fallback using dictionary + GB2312 Level-1 initials
        boolean inAsciiWord = false;
        for (int i = 0; i < src.length(); i++) {
            char c = src.charAt(i);
            if (isHan(c)) {
                inAsciiWord = false;
                String ov = CHAR_OVERRIDES.get(c);
                if (ov != null) {
                    full.append(ov);
                    init.append(ov.charAt(0));
                } else {
                    char gb = gbInitial(c);
                    if (gb != 0) {
                        init.append(gb);
                    }
                }
            } else if (isHangul(c)) {
                inAsciiWord = false;
                init.append(hangulInitial(c));
            } else if (Character.isLetterOrDigit(c)) {
                char lc = Character.toLowerCase(c);
                full.append(lc);
                if (!inAsciiWord) {
                    init.append(lc);
                    inAsciiWord = true;
                }
            } else {
                inAsciiWord = false;
            }
        }
        return new Result(full.toString(), init.toString());
    }

    public static boolean matches(AppItem item, String queryLower) {
        if (queryLower == null || queryLower.isEmpty()) return true;
        if (item.labelLower.contains(queryLower) || item.pkgLower.contains(queryLower)) {
            return true;
        }
        if (item.pinyinInitials != null && item.pinyinInitials.contains(queryLower)) {
            return true;
        }
        if (item.pinyinFull != null && item.pinyinFull.contains(queryLower)) {
            return true;
        }
        for (String tag : item.tags) {
            if (tag.toLowerCase(Locale.ROOT).contains(queryLower)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isHan(char c) {
        return c >= 0x4E00 && c <= 0x9FFF;
    }

    // Korean Hangul syllables -> compatibility choseong (initial consonants) for 초성 search
    private static final String HANGUL_CHOSEONG = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ";

    private static boolean isHangul(char c) {
        return c >= 0xAC00 && c <= 0xD7A3;
    }

    private static char hangulInitial(char c) {
        int idx = (c - 0xAC00) / 588;
        return HANGUL_CHOSEONG.charAt(idx);
    }

    private static String tryIcu(String s) {
        if (ICU_TRANSLITERATOR == null || ICU_TRANSLITERATE_METHOD == null) return null;
        try {
            Object res = ICU_TRANSLITERATE_METHOD.invoke(ICU_TRANSLITERATOR, s);
            return res == null ? null : res.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String stripDiacritics(String s) {
        if (s == null) return "";
        String norm = Normalizer.normalize(s, Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder(norm.length());
        for (int i = 0; i < norm.length(); i++) {
            char c = norm.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) {
                sb.append(Character.toLowerCase(c));
            }
        }
        return sb.toString();
    }

    private static char gbInitial(char c) {
        if (GBK == null) return 0;
        try {
            byte[] bytes = String.valueOf(c).getBytes(GBK);
            if (bytes.length < 2) return 0;
            int area = (bytes[0] & 0xFF) - 160;
            int pos = (bytes[1] & 0xFF) - 160;
            int code = area * 100 + pos;
            if (code >= 1601 && code <= 5589) {
                for (int i = 0; i < FIRST_LETTER.length; i++) {
                    if (code >= SEC_POS[i] && code < SEC_POS[i + 1]) {
                        return FIRST_LETTER[i];
                    }
                }
            }
        } catch (Throwable ignored) {}
        return 0;
    }
}
