package com.zhao.appdrawer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-JVM unit tests verifying RuleEngine, PinyinHelper, and AiClient parsing logic.
 */
public class CoreLogicTest {
    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean cond, String detail) {
        if (cond) {
            passed++;
            System.out.println("  PASS: " + name);
        } else {
            failed++;
            System.out.println("  FAIL: " + name + " -> " + detail);
        }
    }

    public static void main(String[] args) throws Exception {
        String rulesJson = new String(
                Files.readAllBytes(Paths.get("assets/default_rules.json")), StandardCharsets.UTF_8);
        RuleEngine engine = RuleEngine.fromJson(rulesJson);

        System.out.println("=== RuleEngine Tests ===");
        List<String> alipay = engine.categorizeTags("支付宝", "com.eg.android.alipaygphone", null);
        check("Alipay multi-tag", alipay.contains("购物支付") && alipay.contains("金融银行"), alipay.toString());

        List<String> ant = engine.categorizeTags("支付宝蚂蚁", "com.antgroup.wealth", null);
        check("Alipay Ant not shadowed", ant.equals(Collections.singletonList("金融银行")), ant.toString());

        check("QQ邮箱 -> 办公学习",
                "办公学习".equals(engine.categorizePrimary("QQ邮箱", "com.tencent.androidqqmail")),
                engine.categorizePrimary("QQ邮箱", "com.tencent.androidqqmail"));

        check("QQ浏览器 -> 工具",
                "工具".equals(engine.categorizePrimary("QQ浏览器", "com.tencent.mtt")),
                engine.categorizePrimary("QQ浏览器", "com.tencent.mtt"));

        check("QQ -> 社交聊天",
                "社交聊天".equals(engine.categorizePrimary("QQ", "com.tencent.mobileqq")),
                engine.categorizePrimary("QQ", "com.tencent.mobileqq"));

        check("Timer NOT 社交聊天 (word boundary fix)",
                "工具".equals(engine.categorizePrimary("Timer Pro", "com.example.timer")),
                engine.categorizePrimary("Timer Pro", "com.example.timer"));

        check("Runtime NOT 社交聊天",
                "其他".equals(engine.categorizePrimary("App Runtime", "com.example.runtime")),
                engine.categorizePrimary("App Runtime", "com.example.runtime"));

        check("TIM -> 社交聊天",
                "社交聊天".equals(engine.categorizePrimary("TIM", "com.tencent.tim")),
                engine.categorizePrimary("TIM", "com.tencent.tim"));

        check("12306 -> 出行地图",
                "出行地图".equals(engine.categorizePrimary("铁路12306", "com.MobileTicket")),
                engine.categorizePrimary("铁路12306", "com.MobileTicket"));

        check("微信读书 -> 办公学习",
                "办公学习".equals(engine.categorizePrimary("微信读书", "com.tencent.weread")),
                engine.categorizePrimary("微信读书", "com.tencent.weread"));

        check("YouTube -> 视频音乐",
                "视频音乐".equals(engine.categorizePrimary("YouTube", "com.google.android.youtube")),
                engine.categorizePrimary("YouTube", "com.google.android.youtube"));

        check("Gemini -> AI助手",
                "AI助手".equals(engine.categorizePrimary("Gemini", "com.google.android.apps.bard")),
                engine.categorizePrimary("Gemini", "com.google.android.apps.bard"));

        List<String> gmaps = engine.categorizeTags("Google Maps", "com.google.android.apps.maps", null);
        check("Google Maps multi-tag", gmaps.contains("Google系列") && gmaps.contains("出行地图"), gmaps.toString());

        Map<String, String> custom = new HashMap<>();
        custom.put("lab", "科研工具");
        check("Custom rule overrides built-in",
                "科研工具".equals(engine.categorizeTags("My Lab App", "com.google.android.lab", custom).get(0)),
                engine.categorizeTags("My Lab App", "com.google.android.lab", custom).toString());

        check("isValidCategory rejects null/reserved/long/bad chars",
                !RuleEngine.isValidCategory(null)
                        && !RuleEngine.isValidCategory("null")
                        && !RuleEngine.isValidCategory("全部")
                        && !RuleEngine.isValidCategory("常用")
                        && !RuleEngine.isValidCategory("最近")
                        && !RuleEngine.isValidCategory("已隐藏")
                        && !RuleEngine.isValidCategory("a,b")
                        && !RuleEngine.isValidCategory("超长分类名称超过十二个字符限制")
                        && RuleEngine.isValidCategory("科研工具"),
                "validation mismatch");

        check("normalizeCategory merges 工具系统 -> 工具",
                "工具".equals(RuleEngine.normalizeCategory("工具系统")),
                String.valueOf(RuleEngine.normalizeCategory("工具系统")));

        System.out.println("=== PinyinHelper Tests ===");
        PinyinHelper.Result wx = PinyinHelper.convert("微信");
        check("微信 pinyin", "weixin".equals(wx.full) && "wx".equals(wx.initials), wx.full + "/" + wx.initials);

        PinyinHelper.Result zfb = PinyinHelper.convert("支付宝");
        check("支付宝 pinyin", "zhifubao".equals(zfb.full) && "zfb".equals(zfb.initials), zfb.full + "/" + zfb.initials);

        PinyinHelper.Result zgyh = PinyinHelper.convert("中国银行");
        check("中国银行 polyphone 行->h", "zgyh".equals(zgyh.initials), zgyh.full + "/" + zgyh.initials);

        PinyinHelper.Result gm = PinyinHelper.convert("Google Maps");
        check("Google Maps initials", "gm".equals(gm.initials) && "googlemaps".equals(gm.full), gm.full + "/" + gm.initials);

        AppItem wxItem = new AppItem("com.tencent.mm", "", "微信");
        wxItem.pinyinFull = wx.full;
        wxItem.pinyinInitials = wx.initials;
        wxItem.setSingleCategory("社交聊天");
        check("Matches initial wx", PinyinHelper.matches(wxItem, "wx"), "wx");
        check("Matches full weix", PinyinHelper.matches(wxItem, "weix"), "weix");
        check("Matches tag 社交", PinyinHelper.matches(wxItem, "社交"), "社交");
        check("Does not match zfb", !PinyinHelper.matches(wxItem, "zfb"), "zfb");

        System.out.println("=== AiClient Tests ===");
        check("buildChatUrl trailing slash",
                "https://x.com/v1/chat/completions".equals(AiClient.buildChatUrl("https://x.com/v1/")),
                AiClient.buildChatUrl("https://x.com/v1/"));
        check("buildChatUrl no slash",
                "https://x.com/v1/chat/completions".equals(AiClient.buildChatUrl("https://x.com/v1")),
                AiClient.buildChatUrl("https://x.com/v1"));
        check("buildChatUrl idempotent",
                "https://x.com/v1/chat/completions".equals(AiClient.buildChatUrl("https://x.com/v1/chat/completions")),
                AiClient.buildChatUrl("https://x.com/v1/chat/completions"));

        String tricky = "<think>let me check { \"fake.pkg\": \"错误\" } first</think>\n"
                + "Here is your answer:\n```json\n"
                + "{\n  \"com.example.a\": \"工具系统\",\n  \"com.example.b\": null,\n  \"com.example.c\": \"科研工具\",\n  \"com.example.d\": \"全部\"\n}\n```\n"
                + "Note: braces {like this} are ignored.";
        Map<String, String> parsed = AiClient.parseCategoryResponse(tricky);
        check("Strips <think> fake JSON and ignores trailing braces",
                !parsed.containsKey("fake.pkg") && parsed.containsKey("com.example.a"),
                parsed.toString());
        check("Normalizes 工具系统 -> 工具",
                "工具".equals(parsed.get("com.example.a")),
                String.valueOf(parsed.get("com.example.a")));
        check("Guards against JSON null",
                !parsed.containsKey("com.example.b"),
                parsed.toString());
        check("Accepts valid custom category",
                "科研工具".equals(parsed.get("com.example.c")),
                parsed.toString());
        check("Rejects reserved tab 全部",
                !parsed.containsKey("com.example.d"),
                parsed.toString());

        String prompt = AiClient.buildPrompt(
                Arrays.asList("工具", "科研工具"), "实验室归科研工具",
                Collections.singletonList(wxItem));
        check("Prompt propagates dynamic categories",
                prompt.contains("工具、科研工具") && prompt.contains("实验室归科研工具"),
                prompt);

        String sseSample = "data: {\"choices\":[{\"delta\":{\"content\":\"{\\\"com.a\\\":\\\"工具\\\"\"}}]}\n\n"
                + "data: {\"choices\":[{\"delta\":{\"content\":\",\\\"com.b\\\":\\\"游戏\\\"}\"}}]}\n\n"
                + "data: [DONE]\n";
        String sseJoined = AiClient.parseSsePayloadText(sseSample);
        Map<String, String> sseParsed = AiClient.parseCategoryResponse(sseJoined);
        check("SSE stream reassembly + JSON parse",
                "工具".equals(sseParsed.get("com.a")) && "游戏".equals(sseParsed.get("com.b")),
                sseJoined + " -> " + sseParsed);

        check("Gemini endpoint detection",
                AiClient.isGeminiOpenAiEndpoint("https://generativelanguage.googleapis.com/v1beta/openai")
                        && !AiClient.isGeminiOpenAiEndpoint("https://api.deepseek.com/v1"),
                "endpoint detection mismatch");

        check("Fast-fail skips retry on ConnectException / UnknownHostException",
                !AiClient.shouldRetryOnException(new java.net.ConnectException("refused"))
                        && !AiClient.shouldRetryOnException(new java.net.UnknownHostException("no host"))
                        && AiClient.shouldRetryOnException(new java.net.SocketTimeoutException("timeout")),
                "retry policy mismatch");

        check("Preferred reasoning effort minimal for gemini-3.1-flash-lite",
                "minimal".equals(AiClient.preferredReasoningEffort(
                        "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-3.1-flash-lite"))
                        && "low".equals(AiClient.preferredReasoningEffort(
                        "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-3.8-flash"))
                        && AiClient.preferredReasoningEffort("https://api.deepseek.com/v1", "deepseek-chat") == null,
                "reasoning effort mismatch");

        System.out.println("=== Fine-grained & Multi-tag v2.1 Tests ===");
        List<String> tbFlash = engine.categorizeTags("淘宝闪购", "com.taobao.flash", null);
        check("淘宝闪购 -> [外卖, 购物支付]",
                tbFlash.equals(Arrays.asList("外卖", "购物支付")), tbFlash.toString());

        List<String> meituan = engine.categorizeTags("美团", "com.sankuai.meituan", null);
        check("美团 -> [外卖, 餐饮美食]",
                meituan.equals(Arrays.asList("外卖", "餐饮美食")), meituan.toString());

        List<String> mtWm = engine.categorizeTags("美团外卖", "com.sankuai.meituan.takeoutnew", null);
        check("美团外卖 -> [外卖]",
                mtWm.equals(Collections.singletonList("外卖")), mtWm.toString());

        List<String> jg12123 = engine.categorizeTags("交管12123", "com.tmri.app.main", null);
        check("交管12123 -> [政务社保, 出行地图]",
                jg12123.equals(Arrays.asList("政务社保", "出行地图")), jg12123.toString());

        check("陕西社会保险 -> 政务社保 (not 金融银行)",
                "政务社保".equals(engine.categorizePrimary("陕西社会保险", "cn.gov.sx.si")),
                engine.categorizePrimary("陕西社会保险", "cn.gov.sx.si"));

        check("个人所得税 -> 政务社保",
                "政务社保".equals(engine.categorizePrimary("个人所得税", "cn.gov.tax.its")),
                engine.categorizePrimary("个人所得税", "cn.gov.tax.its"));

        check("国家网络身份认证 -> 政务社保",
                "政务社保".equals(engine.categorizePrimary("国家网络身份认证", "cn.gov.cyberspace.id")),
                engine.categorizePrimary("国家网络身份认证", "cn.gov.cyberspace.id"));

        check("网上国网 -> 缴费通信",
                "缴费通信".equals(engine.categorizePrimary("网上国网", "com.sgcc.wsgw.cn")),
                engine.categorizePrimary("网上国网", "com.sgcc.wsgw.cn"));

        check("中国联通 -> 缴费通信",
                "缴费通信".equals(engine.categorizePrimary("中国联通", "com.sinovatech.unicom.ui")),
                engine.categorizePrimary("中国联通", "com.sinovatech.unicom.ui"));

        check("移动和小区 -> 缴费通信",
                "缴费通信".equals(engine.categorizePrimary("移动和小区", "com.cmcc.community")),
                engine.categorizePrimary("移动和小区", "com.cmcc.community"));

        check("BOSS直聘 -> 求职招聘",
                "求职招聘".equals(engine.categorizePrimary("BOSS直聘", "com.hpbr.bosszhipin")),
                engine.categorizePrimary("BOSS直聘", "com.hpbr.bosszhipin"));

        check("OPPO健康 -> 运动健康",
                "运动健康".equals(engine.categorizePrimary("OPPO健康", "com.heytap.health")),
                engine.categorizePrimary("OPPO健康", "com.heytap.health"));

        check("一加社区 -> 数码社区",
                "数码社区".equals(engine.categorizePrimary("一加社区", "com.oneplus.bbs")),
                engine.categorizePrimary("一加社区", "com.oneplus.bbs"));

        check("小刀智行 -> 出行地图",
                "出行地图".equals(engine.categorizePrimary("小刀智行", "com.xiaodao.ebike")),
                engine.categorizePrimary("小刀智行", "com.xiaodao.ebike"));

        check("天气 -> 工具",
                "工具".equals(engine.categorizePrimary("天气", "com.coloros.weather2")),
                engine.categorizePrimary("天气", "com.coloros.weather2"));

        String multiPrompt = AiClient.buildPrompt(Arrays.asList("外卖", "购物支付"), "", Collections.singletonList(wxItem));
        check("v2.1 AI prompt encourages fine-grained multi-tag classification",
                multiPrompt.contains("宁细勿粗") && multiPrompt.contains("淘宝闪购") && multiPrompt.contains("允许重复"),
                multiPrompt);

        String multiRaw = "<think>fake {\"x\":[\"y\"]}</think>\n```json\n"
                + "{\"com.tb\":[\"外卖\",\"购物支付\",\"其他\",\"外卖\"],"
                + "\"com.str\":\"外卖,购物支付\","
                + "\"com.cap\":[\"A\",\"B\",\"C\",\"D\"],"
                + "\"com.bad\":[\"全部\",null,\"工具系统\"]}\n```";
        Map<String, List<String>> multiParsed = AiClient.parseMultiCategoryResponse(multiRaw);
        check("parseMultiCategoryResponse array + dedup + strip 其他",
                Arrays.asList("外卖", "购物支付").equals(multiParsed.get("com.tb")),
                String.valueOf(multiParsed.get("com.tb")));
        check("parseMultiCategoryResponse comma string fallback",
                Arrays.asList("外卖", "购物支付").equals(multiParsed.get("com.str")),
                String.valueOf(multiParsed.get("com.str")));
        check("parseMultiCategoryResponse caps at 3 tags",
                Arrays.asList("A", "B", "C").equals(multiParsed.get("com.cap")),
                String.valueOf(multiParsed.get("com.cap")));
        check("parseMultiCategoryResponse filters reserved/null and normalizes",
                Collections.singletonList("工具").equals(multiParsed.get("com.bad")),
                String.valueOf(multiParsed.get("com.bad")));

        System.out.println("=== v2.1.1 Misclassification Fixes & Hints ===");
        check("Kromite -> 浏览器",
                "浏览器".equals(engine.categorizePrimary("Kromite", "org.cromite.kromite")),
                engine.categorizePrimary("Kromite", "org.cromite.kromite"));
        check("Lindo -> 数码社区",
                "数码社区".equals(engine.categorizePrimary("Lindo", "com.lucaslus.lindo")),
                engine.categorizePrimary("Lindo", "com.lucaslus.lindo"));
        check("Eta Flat -> AI助手",
                "AI助手".equals(engine.categorizePrimary("Eta Flat", "dev.zhengnan.etaflat")),
                engine.categorizePrimary("Eta Flat", "dev.zhengnan.etaflat"));
        check("抖音商城 -> 购物支付 (not 视频音乐)",
                "购物支付".equals(engine.categorizePrimary("抖音商城", "com.ss.android.ugc.livelite")),
                engine.categorizePrimary("抖音商城", "com.ss.android.ugc.livelite"));
        List<String> chromeTags = engine.categorizeTags("Chrome", "com.android.chrome", null);
        check("Chrome -> [Google系列, 浏览器]",
                chromeTags.equals(Arrays.asList("Google系列", "浏览器")), chromeTags.toString());

        Map<String, List<String>> hints = new HashMap<>();
        hints.put(wxItem.pkg, Collections.singletonList("社交聊天"));
        String hintPrompt = AiClient.buildPrompt(Arrays.asList("社交聊天", "浏览器"), "",
                Collections.singletonList(wxItem), hints);
        check("AI prompt carries high-confidence 已知 hint and anti-misclassification rules",
                hintPrompt.contains("|已知:社交聊天") && hintPrompt.contains("Kromite")
                        && hintPrompt.contains("Eta Flat") && hintPrompt.contains("Lindo")
                        && hintPrompt.contains("抖音商城"),
                hintPrompt);

        System.out.println("=== v2.2.0 Expanded Offline Rules ===");
        check("夸克网盘 -> 网盘存储 (not 浏览器)",
                "网盘存储".equals(engine.categorizePrimary("夸克网盘", "com.quark.drive")),
                engine.categorizePrimary("夸克网盘", "com.quark.drive"));
        check("Clash Meta -> 网络代理",
                "网络代理".equals(engine.categorizePrimary("Clash Meta", "com.github.metacubex.clash")),
                engine.categorizePrimary("Clash Meta", "com.github.metacubex.clash"));
        check("Bitwarden -> 密码安全",
                "密码安全".equals(engine.categorizePrimary("Bitwarden", "com.x8bit.bitwarden")),
                engine.categorizePrimary("Bitwarden", "com.x8bit.bitwarden"));
        check("Fennec -> 浏览器",
                "浏览器".equals(engine.categorizePrimary("Fennec", "org.mozilla.fennec_fdroid")),
                engine.categorizePrimary("Fennec", "org.mozilla.fennec_fdroid"));
        check("Noutube -> 视频音乐",
                "视频音乐".equals(engine.categorizePrimary("Noutube", "com.noutube.app")),
                engine.categorizePrimary("Noutube", "com.noutube.app"));
        check("Librera -> 办公学习",
                "办公学习".equals(engine.categorizePrimary("Librera", "com.foobnix.pro.pdf.reader")),
                engine.categorizePrimary("Librera", "com.foobnix.pro.pdf.reader"));
        check("Gopeed -> 工具",
                "工具".equals(engine.categorizePrimary("Gopeed", "com.gopeed.app")),
                engine.categorizePrimary("Gopeed", "com.gopeed.app"));
        check("金铲铲之战 -> 游戏",
                "游戏".equals(engine.categorizePrimary("金铲铲之战", "com.tencent.jkchess")),
                engine.categorizePrimary("金铲铲之战", "com.tencent.jkchess"));
        List<String> luckinTags = engine.categorizeTags("瑞幸咖啡", "com.lucky.luckyclient", null);
        check("瑞幸咖啡 -> [餐饮美食, 外卖]",
                luckinTags.equals(Arrays.asList("餐饮美食", "外卖")), luckinTags.toString());
        List<String> feishuTags = engine.categorizeTags("飞书", "com.ss.android.lark", null);
        check("飞书 -> [办公学习, 社交聊天]",
                feishuTags.equals(Arrays.asList("办公学习", "社交聊天")), feishuTags.toString());

        System.out.println("\nTOTAL: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
