package com.zhao.appdrawer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Pure-JVM unit tests verifying RuleEngine, PinyinHelper (Korean choseong search),
 * and AiClient parsing/prompt logic against the Korean rule set.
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

        System.out.println("=== RuleEngine Core Tests ===");
        check("Timer -> 도구", "도구".equals(engine.categorizePrimary("Timer Pro", "com.example.timer")),
                engine.categorizePrimary("Timer Pro", "com.example.timer"));

        check("Unknown app falls back to 도구 (no 기타)",
                "도구".equals(engine.categorizePrimary("App Runtime", "com.example.runtime")),
                engine.categorizePrimary("App Runtime", "com.example.runtime"));

        check("Unknown system app falls back to 시스템",
                "시스템".equals(engine.categorizePrimary("App Runtime", "com.example.runtime",
                        RuleEngine.APP_CATEGORY_UNDEFINED, true)),
                engine.categorizePrimary("App Runtime", "com.example.runtime",
                        RuleEngine.APP_CATEGORY_UNDEFINED, true));

        check("ApplicationInfo CATEGORY_GAME -> 게임",
                "게임".equals(engine.categorizePrimary("알수없는앱", "com.unknown.zzz",
                        RuleEngine.APP_CATEGORY_GAME, false)),
                engine.categorizePrimary("알수없는앱", "com.unknown.zzz", RuleEngine.APP_CATEGORY_GAME, false));
        check("ApplicationInfo CATEGORY_VIDEO -> 영상·음악",
                "영상·음악".equals(engine.categorizePrimary("알수없는앱", "com.unknown.zzz",
                        RuleEngine.APP_CATEGORY_VIDEO, false)),
                engine.categorizePrimary("알수없는앱", "com.unknown.zzz", RuleEngine.APP_CATEGORY_VIDEO, false));
        check("ApplicationInfo CATEGORY_AUDIO -> 영상·음악",
                "영상·음악".equals(engine.categorizePrimary("알수없는앱", "com.unknown.zzz",
                        RuleEngine.APP_CATEGORY_AUDIO, false)),
                engine.categorizePrimary("알수없는앱", "com.unknown.zzz", RuleEngine.APP_CATEGORY_AUDIO, false));
        check("ApplicationInfo CATEGORY_IMAGE -> 사진·편집",
                "사진·편집".equals(engine.categorizePrimary("알수없는앱", "com.unknown.zzz",
                        RuleEngine.APP_CATEGORY_IMAGE, false)),
                engine.categorizePrimary("알수없는앱", "com.unknown.zzz", RuleEngine.APP_CATEGORY_IMAGE, false));
        check("ApplicationInfo CATEGORY_SOCIAL -> 소셜·메신저",
                "소셜·메신저".equals(engine.categorizePrimary("알수없는앱", "com.unknown.zzz",
                        RuleEngine.APP_CATEGORY_SOCIAL, false)),
                engine.categorizePrimary("알수없는앱", "com.unknown.zzz", RuleEngine.APP_CATEGORY_SOCIAL, false));
        check("ApplicationInfo CATEGORY_NEWS -> 생활서비스",
                "생활서비스".equals(engine.categorizePrimary("알수없는앱", "com.unknown.zzz",
                        RuleEngine.APP_CATEGORY_NEWS, false)),
                engine.categorizePrimary("알수없는앱", "com.unknown.zzz", RuleEngine.APP_CATEGORY_NEWS, false));
        check("ApplicationInfo CATEGORY_MAPS -> 지도·교통",
                "지도·교통".equals(engine.categorizePrimary("알수없는앱", "com.unknown.zzz",
                        RuleEngine.APP_CATEGORY_MAPS, false)),
                engine.categorizePrimary("알수없는앱", "com.unknown.zzz", RuleEngine.APP_CATEGORY_MAPS, false));
        check("ApplicationInfo CATEGORY_PRODUCTIVITY -> 업무·학습",
                "업무·학습".equals(engine.categorizePrimary("알수없는앱", "com.unknown.zzz",
                        RuleEngine.APP_CATEGORY_PRODUCTIVITY, false)),
                engine.categorizePrimary("알수없는앱", "com.unknown.zzz", RuleEngine.APP_CATEGORY_PRODUCTIVITY, false));
        check("ApplicationInfo CATEGORY_ACCESSIBILITY -> 도구",
                "도구".equals(engine.categorizePrimary("알수없는앱", "com.unknown.zzz",
                        RuleEngine.APP_CATEGORY_ACCESSIBILITY, false)),
                engine.categorizePrimary("알수없는앱", "com.unknown.zzz", RuleEngine.APP_CATEGORY_ACCESSIBILITY, false));
        check("Rules take priority over ApplicationInfo.category",
                "소셜·메신저".equals(engine.categorizePrimary("카카오톡", "com.kakao.talk",
                        RuleEngine.APP_CATEGORY_GAME, false)),
                engine.categorizePrimary("카카오톡", "com.kakao.talk", RuleEngine.APP_CATEGORY_GAME, false));

        check("YouTube -> 영상·음악", "영상·음악".equals(engine.categorizePrimary("YouTube", "com.google.android.youtube")),
                engine.categorizePrimary("YouTube", "com.google.android.youtube"));

        check("Gemini -> AI·생산성", "AI·생산성".equals(engine.categorizePrimary("Gemini", "com.google.android.apps.bard")),
                engine.categorizePrimary("Gemini", "com.google.android.apps.bard"));

        List<String> gmaps = engine.categorizeTags("Google Maps", "com.google.android.apps.maps", null);
        check("Google Maps multi-tag", gmaps.contains("Google 앱") && gmaps.contains("지도·교통"), gmaps.toString());

        Map<String, String> custom = new HashMap<>();
        custom.put("lab", "연구도구");
        check("Custom rule overrides built-in",
                "연구도구".equals(engine.categorizeTags("My Lab App", "com.google.android.lab", custom).get(0)),
                engine.categorizeTags("My Lab App", "com.google.android.lab", custom).toString());

        check("isValidCategory rejects null/reserved/기타/long/bad chars",
                !RuleEngine.isValidCategory(null)
                        && !RuleEngine.isValidCategory("null")
                        && !RuleEngine.isValidCategory("기타")
                        && !RuleEngine.isValidCategory("전체")
                        && !RuleEngine.isValidCategory("자주 쓰는 앱")
                        && !RuleEngine.isValidCategory("최근")
                        && !RuleEngine.isValidCategory("숨긴 앱")
                        && !RuleEngine.isValidCategory("a,b")
                        && !RuleEngine.isValidCategory("열두글자를초과하는아주긴분류명입니다")
                        && RuleEngine.isValidCategory("연구도구"),
                "validation mismatch");

        check("normalizeCategory legacy merge 工具系统 -> 도구",
                "도구".equals(RuleEngine.normalizeCategory("工具系统")),
                String.valueOf(RuleEngine.normalizeCategory("工具系统")));
        check("normalizeCategory retires 기타 -> null",
                RuleEngine.normalizeCategory("기타") == null && RuleEngine.normalizeCategory("其他") == null,
                String.valueOf(RuleEngine.normalizeCategory("기타")));

        System.out.println("=== Chinese Rules Removed Tests ===");
        check("微信 has no Chinese rule -> fallback 도구",
                "도구".equals(engine.categorizePrimary("微信", "com.tencent.mm")),
                engine.categorizePrimary("微信", "com.tencent.mm"));
        check("QQ has no Chinese rule -> fallback 도구",
                "도구".equals(engine.categorizePrimary("QQ", "com.tencent.mobileqq")),
                engine.categorizePrimary("QQ", "com.tencent.mobileqq"));

        JSONObject ruleRoot = new JSONObject(rulesJson);
        Pattern hanzi = Pattern.compile("[\\u4e00-\\u9fff]");
        int hanziHits = 0;
        JSONArray excArr = ruleRoot.optJSONArray("exceptions");
        for (int i = 0; excArr != null && i < excArr.length(); i++) {
            JSONObject ex = excArr.optJSONObject(i);
            if (ex != null && hanzi.matcher(ex.optString("match", "")).find()) hanziHits++;
        }
        JSONObject ruleObj = ruleRoot.optJSONObject("rules");
        JSONArray names = ruleObj != null ? ruleObj.names() : null;
        for (int i = 0; names != null && i < names.length(); i++) {
            JSONArray arr = ruleObj.optJSONArray(names.getString(i));
            for (int j = 0; arr != null && j < arr.length(); j++) {
                if (hanzi.matcher(arr.optString(j, "")).find()) hanziHits++;
            }
        }
        check("No Hanzi in exceptions or rule tokens", hanziHits == 0, "hanziHits=" + hanziHits);

        int chineseBrandHits = 0;
        String[] blockedBrands = {"wechat", "alipay", "taobao", "pinduoduo", "douyin", "bilibili",
                "qqmusic", "meituan", "xiaohongshu", "weibo", "zhihu", "tencent", "iqiyi", "youku", "quark"};
        for (int i = 0; names != null && i < names.length(); i++) {
            JSONArray arr = ruleObj.optJSONArray(names.getString(i));
            for (int j = 0; arr != null && j < arr.length(); j++) {
                String low = arr.optString(j, "").toLowerCase();
                for (String b : blockedBrands) {
                    if (low.contains(b)) chineseBrandHits++;
                }
            }
        }
        for (int i = 0; excArr != null && i < excArr.length(); i++) {
            JSONObject ex = excArr.optJSONObject(i);
            String low = ex == null ? "" : ex.optString("match", "").toLowerCase();
            for (String b : blockedBrands) {
                if (low.contains(b)) chineseBrandHits++;
            }
        }
        check("No Chinese app brand rules remain", chineseBrandHits == 0, "hits=" + chineseBrandHits);

        System.out.println("=== Korean App Classification Tests ===");
        check("카카오톡 -> 소셜·메신저",
                "소셜·메신저".equals(engine.categorizePrimary("카카오톡", "com.kakao.talk")),
                engine.categorizePrimary("카카오톡", "com.kakao.talk"));
        List<String> kpay = engine.categorizeTags("카카오페이", "com.kakaopay.app", null);
        check("카카오페이 -> [쇼핑·결제, 금융·은행]", kpay.equals(Arrays.asList("쇼핑·결제", "금융·은행")), kpay.toString());
        check("카카오뱅크 -> 금융·은행",
                "금융·은행".equals(engine.categorizePrimary("카카오뱅크", "com.kakaobank.channel")),
                engine.categorizePrimary("카카오뱅크", "com.kakaobank.channel"));
        check("토스 -> 금융·은행",
                "금융·은행".equals(engine.categorizePrimary("토스", "com.viva.republica.toss")),
                engine.categorizePrimary("토스", "com.viva.republica.toss"));
        check("KB국민은행 -> 금융·은행",
                "금융·은행".equals(engine.categorizePrimary("KB국민은행", "com.kbstar.kbbanking")),
                engine.categorizePrimary("KB국민은행", "com.kbstar.kbbanking"));
        check("신한은행 -> 금융·은행",
                "금융·은행".equals(engine.categorizePrimary("신한은행", "com.shinhan.sbanking")),
                engine.categorizePrimary("신한은행", "com.shinhan.sbanking"));
        check("우리은행 -> 금융·은행",
                "금융·은행".equals(engine.categorizePrimary("우리은행", "com.wooribank.smart")),
                engine.categorizePrimary("우리은행", "com.wooribank.smart"));
        check("하나은행 -> 금융·은행",
                "금융·은행".equals(engine.categorizePrimary("하나은행", "com.hanabank.ha000")),
                engine.categorizePrimary("하나은행", "com.hanabank.ha000"));
        List<String> wallet = engine.categorizeTags("삼성월렛", "com.samsung.android.spay", null);
        check("삼성월렛 -> [금융·은행, 쇼핑·결제]", wallet.equals(Arrays.asList("금융·은행", "쇼핑·결제")), wallet.toString());

        check("쿠팡 -> 쇼핑·결제", "쇼핑·결제".equals(engine.categorizePrimary("쿠팡", "com.coupang.mobile")),
                engine.categorizePrimary("쿠팡", "com.coupang.mobile"));
        check("쿠팡플레이 -> 영상·음악", "영상·음악".equals(engine.categorizePrimary("쿠팡플레이", "com.coupang.mobile.play")),
                engine.categorizePrimary("쿠팡플레이", "com.coupang.mobile.play"));
        check("배달의민족 -> 배달", "배달".equals(engine.categorizePrimary("배달의민족", "com.baemin.order")),
                engine.categorizePrimary("배달의민족", "com.baemin.order"));
        check("당근 -> 쇼핑·결제", "쇼핑·결제".equals(engine.categorizePrimary("당근", "com.towneers.www")),
                engine.categorizePrimary("당근", "com.towneers.www"));
        check("무신사 -> 쇼핑·결제", "쇼핑·결제".equals(engine.categorizePrimary("무신사", "com.musinsa.store")),
                engine.categorizePrimary("무신사", "com.musinsa.store"));
        check("올리브영 -> 쇼핑·결제", "쇼핑·결제".equals(engine.categorizePrimary("올리브영", "com.cj.oliveyoung")),
                engine.categorizePrimary("올리브영", "com.cj.oliveyoung"));
        check("마켓컬리 -> 장보기·마트", "장보기·마트".equals(engine.categorizePrimary("마켓컬리", "com.kurly.mobile")),
                engine.categorizePrimary("마켓컬리", "com.kurly.mobile"));

        check("네이버 -> 생활서비스", "생활서비스".equals(engine.categorizePrimary("네이버", "com.nhn.android.search")),
                engine.categorizePrimary("네이버", "com.nhn.android.search"));
        check("네이버 지도 -> 지도·교통", "지도·교통".equals(engine.categorizePrimary("네이버 지도", "com.nhn.android.nmap")),
                engine.categorizePrimary("네이버 지도", "com.nhn.android.nmap"));
        check("카카오맵 -> 지도·교통", "지도·교통".equals(engine.categorizePrimary("카카오맵", "net.daum.android.map")),
                engine.categorizePrimary("카카오맵", "net.daum.android.map"));
        check("티맵 -> 지도·교통", "지도·교통".equals(engine.categorizePrimary("T map", "com.skt.tmap.ku")),
                engine.categorizePrimary("T map", "com.skt.tmap.ku"));
        check("카카오T -> 지도·교통", "지도·교통".equals(engine.categorizePrimary("카카오T", "com.kakao.taxi")),
                engine.categorizePrimary("카카오T", "com.kakao.taxi"));
        check("코레일톡 -> 지도·교통", "지도·교통".equals(engine.categorizePrimary("코레일톡", "com.korail.talk")),
                engine.categorizePrimary("코레일톡", "com.korail.talk"));
        check("SRT -> 지도·교통", "지도·교통".equals(engine.categorizePrimary("SRT", "kr.co.srail.srt")),
                engine.categorizePrimary("SRT", "kr.co.srail.srt"));
        check("야놀자 -> 지도·교통", "지도·교통".equals(engine.categorizePrimary("야놀자", "com.yanolja.app")),
                engine.categorizePrimary("야놀자", "com.yanolja.app"));
        check("여기어때 -> 지도·교통", "지도·교통".equals(engine.categorizePrimary("여기어때", "com.goodchoice.android.ohgoodchoice")),
                engine.categorizePrimary("여기어때", "com.goodchoice.android.ohgoodchoice"));

        check("유튜브 -> 영상·음악", "영상·음악".equals(engine.categorizePrimary("유튜브", "com.google.android.youtube")),
                engine.categorizePrimary("유튜브", "com.google.android.youtube"));
        check("넷플릭스 -> 영상·음악", "영상·음악".equals(engine.categorizePrimary("넷플릭스", "com.netflix.mediaclient")),
                engine.categorizePrimary("넷플릭스", "com.netflix.mediaclient"));
        check("웨이브 -> 영상·음악", "영상·음악".equals(engine.categorizePrimary("웨이브", "kr.co.wavve.app")),
                engine.categorizePrimary("웨이브", "kr.co.wavve.app"));
        check("티빙 -> 영상·음악", "영상·음악".equals(engine.categorizePrimary("티빙", "net.cj.cjhv.gs.tving")),
                engine.categorizePrimary("티빙", "net.cj.cjhv.gs.tving"));
        check("멜론 -> 영상·음악", "영상·음악".equals(engine.categorizePrimary("멜론", "com.iloen.melon")),
                engine.categorizePrimary("멜론", "com.iloen.melon"));
        check("CGV -> 생활서비스", "생활서비스".equals(engine.categorizePrimary("CGV", "com.cgv.android.movieapp")),
                engine.categorizePrimary("CGV", "com.cgv.android.movieapp"));
        check("메가박스 -> 생활서비스 (not 클라우드)", "생활서비스".equals(engine.categorizePrimary("메가박스", "com.megabox.mop")),
                engine.categorizePrimary("메가박스", "com.megabox.mop"));
        check("롯데시네마 -> 생활서비스", "생활서비스".equals(engine.categorizePrimary("롯데시네마", "com.lottecinema.loti")),
                engine.categorizePrimary("롯데시네마", "com.lottecinema.loti"));

        check("밀리의서재 -> 업무·학습", "업무·학습".equals(engine.categorizePrimary("밀리의 서재", "kr.co.millie.millieshelf")),
                engine.categorizePrimary("밀리의 서재", "kr.co.millie.millieshelf"));
        check("노션 -> 업무·학습", "업무·학습".equals(engine.categorizePrimary("노션", "notion.id")),
                engine.categorizePrimary("노션", "notion.id"));
        check("슬랙 -> 업무·학습", "업무·학습".equals(engine.categorizePrimary("Slack", "com.Slack")),
                engine.categorizePrimary("Slack", "com.Slack"));
        check("듀오링고 -> 업무·학습", "업무·학습".equals(engine.categorizePrimary("듀오링고", "com.duolingo")),
                engine.categorizePrimary("듀오링고", "com.duolingo"));
        check("삼성 노트 -> 도구", "도구".equals(engine.categorizePrimary("삼성 노트", "com.samsung.android.app.notes")),
                engine.categorizePrimary("삼성 노트", "com.samsung.android.app.notes"));
        check("삼성 인터넷 -> 브라우저", "브라우저".equals(engine.categorizePrimary("삼성 인터넷", "com.sec.android.app.sbrowser")),
                engine.categorizePrimary("삼성 인터넷", "com.sec.android.app.sbrowser"));

        check("삼성헬스 -> 운동·건강", "운동·건강".equals(engine.categorizePrimary("삼성헬스", "com.sec.android.app.shealth")),
                engine.categorizePrimary("삼성헬스", "com.sec.android.app.shealth"));
        check("정부24 -> 공공·행정", "공공·행정".equals(engine.categorizePrimary("정부24", "kr.go.gov24")),
                engine.categorizePrimary("정부24", "kr.go.gov24"));
        check("실손24 -> 금융·은행", "금융·은행".equals(engine.categorizePrimary("실손24", "kr.or.knia.silson24")),
                engine.categorizePrimary("실손24", "kr.or.knia.silson24"));
        check("홈택스 -> 공공·행정", "공공·행정".equals(engine.categorizePrimary("홈택스", "kr.go.nts.homtax")),
                engine.categorizePrimary("홈택스", "kr.go.nts.homtax"));
        check("PASS -> 공공·행정", "공공·행정".equals(engine.categorizePrimary("PASS", "com.sktelecom.telecom.sx2b")),
                engine.categorizePrimary("PASS", "com.sktelecom.telecom.sx2b"));
        check("리니지M -> 게임 (not 소셜 line)", "게임".equals(engine.categorizePrimary("리니지M", "com.ncsoft.lineagem")),
                engine.categorizePrimary("리니지M", "com.ncsoft.lineagem"));
        check("Clash Royale -> 게임 (not VPN clash)", "게임".equals(engine.categorizePrimary("Clash Royale", "com.supercell.clashroyale")),
                engine.categorizePrimary("Clash Royale", "com.supercell.clashroyale"));
        check("갤럭시 스토어 -> 시스템", "시스템".equals(engine.categorizePrimary("갤럭시 스토어", "com.sec.android.app.samsungapps")),
                engine.categorizePrimary("갤럭시 스토어", "com.sec.android.app.samsungapps"));
        check("쿠팡이츠 -> 배달", "배달".equals(engine.categorizePrimary("쿠팡이츠", "com.coupang.rocketdelivery")),
                engine.categorizePrimary("쿠팡이츠", "com.coupang.rocketdelivery"));
        check("스타벅스 -> 외식·카페", "외식·카페".equals(engine.categorizePrimary("스타벅스", "com.starbucks.co.kr")),
                engine.categorizePrimary("스타벅스", "com.starbucks.co.kr"));
        check("CJ대한통운 -> 택배·배송", "택배·배송".equals(engine.categorizePrimary("CJ대한통운", "kr.co.cjlogistics.cjlogisticsapp")),
                engine.categorizePrimary("CJ대한통운", "kr.co.cjlogistics.cjlogisticsapp"));
        check("T월드 -> 통신·공과금", "통신·공과금".equals(engine.categorizePrimary("T월드", "com.sktelecom.tw")),
                engine.categorizePrimary("T월드", "com.sktelecom.tw"));
        check("직방 -> 부동산·주거", "부동산·주거".equals(engine.categorizePrimary("직방", "com.zigbang")),
                engine.categorizePrimary("직방", "com.zigbang"));
        check("잡코리아 -> 취업·구인", "취업·구인".equals(engine.categorizePrimary("잡코리아", "com.jobkorea.app")),
                engine.categorizePrimary("잡코리아", "com.jobkorea.app"));
        check("디시인사이드 -> IT·커뮤니티", "IT·커뮤니티".equals(engine.categorizePrimary("디시인사이드", "com.dcinside.app")),
                engine.categorizePrimary("디시인사이드", "com.dcinside.app"));
        check("당근마켓 -> 쇼핑·결제", "쇼핑·결제".equals(engine.categorizePrimary("당근마켓", "com.towneers.www")),
                engine.categorizePrimary("당근마켓", "com.towneers.www"));

        System.out.println("=== New Korean Keyword Coverage Tests ===");
        check("동네 마트 -> 장보기·마트 (마트 lookbehind)",
                "장보기·마트".equals(engine.categorizePrimary("동네 마트", "com.example.mart")),
                engine.categorizePrimary("동네 마트", "com.example.mart"));
        check("스마트스토어 -> 쇼핑·결제 (not 스마트→마트)",
                "쇼핑·결제".equals(engine.categorizePrimary("스마트스토어", "com.example.smartstore")),
                engine.categorizePrimary("스마트스토어", "com.example.smartstore"));
        check("스마트싱스 -> 시스템 (not 장보기)",
                "시스템".equals(engine.categorizePrimary("스마트싱스", "com.samsung.android.oneconnect")),
                engine.categorizePrimary("스마트싱스", "com.samsung.android.oneconnect"));
        check("카드게임 -> 게임 (not 금융)",
                "게임".equals(engine.categorizePrimary("카드게임", "com.example.cardgame")),
                engine.categorizePrimary("카드게임", "com.example.cardgame"));
        check("모바일 카드 -> 금융·은행",
                "금융·은행".equals(engine.categorizePrimary("모바일 카드", "com.example.card")),
                engine.categorizePrimary("모바일 카드", "com.example.card"));
        check("오늘의 뉴스 -> 생활서비스",
                "생활서비스".equals(engine.categorizePrimary("오늘의 뉴스", "com.example.news")),
                engine.categorizePrimary("오늘의 뉴스", "com.example.news"));
        check("모바일 백신 -> 비밀번호·보안",
                "비밀번호·보안".equals(engine.categorizePrimary("모바일 백신", "com.example.vaccine")),
                engine.categorizePrimary("모바일 백신", "com.example.vaccine"));
        check("엑셀 뷰어 -> 업무·학습",
                "업무·학습".equals(engine.categorizePrimary("엑셀 뷰어", "com.example.excel")),
                engine.categorizePrimary("엑셀 뷰어", "com.example.excel"));
        check("항공권 예약 -> 지도·교통",
                "지도·교통".equals(engine.categorizePrimary("항공권 예약", "com.example.flight")),
                engine.categorizePrimary("항공권 예약", "com.example.flight"));
        check("심야 라디오 -> 영상·음악",
                "영상·음악".equals(engine.categorizePrimary("심야 라디오", "com.example.radio")),
                engine.categorizePrimary("심야 라디오", "com.example.radio"));
        check("도서관 -> 업무·학습",
                "업무·학습".equals(engine.categorizePrimary("우리 도서관", "com.example.library")),
                engine.categorizePrimary("우리 도서관", "com.example.library"));
        check("인공지능 비서 -> AI·생산성",
                "AI·생산성".equals(engine.categorizePrimary("인공지능 비서", "com.example.aiapp")),
                engine.categorizePrimary("인공지능 비서", "com.example.aiapp"));

        System.out.println("=== PinyinHelper & Korean Choseong Tests ===");
        PinyinHelper.Result gm = PinyinHelper.convert("Google Maps");
        check("Google Maps initials", "gm".equals(gm.initials) && "googlemaps".equals(gm.full), gm.full + "/" + gm.initials);

        PinyinHelper.Result kakao = PinyinHelper.convert("카카오톡");
        check("카카오톡 choseong initials", "ㅋㅋㅇㅌ".equals(kakao.initials), "'" + kakao.initials + "'");
        PinyinHelper.Result naver = PinyinHelper.convert("네이버 지도");
        check("네이버 지도 choseong initials", "ㄴㅇㅂㅈㄷ".equals(naver.initials), "'" + naver.initials + "'");

        AppItem kakaoItem = new AppItem("com.kakao.talk", "", "카카오톡");
        kakaoItem.pinyinFull = kakao.full;
        kakaoItem.pinyinInitials = kakao.initials;
        kakaoItem.setSingleCategory("소셜·메신저");
        check("Korean matches full name 카카오", PinyinHelper.matches(kakaoItem, "카카오"), "카카오");
        check("Korean matches choseong ㅋㅋㅇㅌ", PinyinHelper.matches(kakaoItem, "ㅋㅋㅇㅌ"), "ㅋㅋㅇㅌ");
        check("Korean matches by package kakao", PinyinHelper.matches(kakaoItem, "kakao"), "kakao");
        check("Korean does not match ㅎㅎ", !PinyinHelper.matches(kakaoItem, "ㅎㅎ"), "ㅎㅎ");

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

        String tricky = "<think>let me check { \"fake.pkg\": \"오류\" } first</think>\n"
                + "Here is your answer:\n```json\n"
                + "{\n  \"com.example.a\": \"工具系统\",\n  \"com.example.b\": null,\n  \"com.example.c\": \"연구도구\",\n  \"com.example.d\": \"전체\"\n}\n```\n"
                + "Note: braces {like this} are ignored.";
        Map<String, String> parsed = AiClient.parseCategoryResponse(tricky);
        check("Strips <think> fake JSON and ignores trailing braces",
                !parsed.containsKey("fake.pkg") && parsed.containsKey("com.example.a"),
                parsed.toString());
        check("Normalizes legacy 工具系统 -> 도구",
                "도구".equals(parsed.get("com.example.a")),
                String.valueOf(parsed.get("com.example.a")));
        check("Guards against JSON null",
                !parsed.containsKey("com.example.b"),
                parsed.toString());
        check("Accepts valid custom category",
                "연구도구".equals(parsed.get("com.example.c")),
                parsed.toString());
        check("Rejects reserved tab 전체",
                !parsed.containsKey("com.example.d"),
                parsed.toString());

        AppItem sampleItem = new AppItem("com.kakao.talk", "", "카카오톡");
        String prompt = AiClient.buildPrompt(
                Arrays.asList("도구", "연구도구"), "실험실 앱은 연구도구로",
                Collections.singletonList(sampleItem));
        check("Prompt propagates dynamic categories",
                prompt.contains("도구、연구도구") && prompt.contains("실험실 앱은 연구도구로"),
                prompt);

        String sseSample = "data: {\"choices\":[{\"delta\":{\"content\":\"{\\\"com.a\\\":\\\"도구\\\"\"}}]}\n\n"
                + "data: {\"choices\":[{\"delta\":{\"content\":\",\\\"com.b\\\":\\\"게임\\\"}\"}}]}\n\n"
                + "data: [DONE]\n";
        String sseJoined = AiClient.parseSsePayloadText(sseSample);
        Map<String, String> sseParsed = AiClient.parseCategoryResponse(sseJoined);
        check("SSE stream reassembly + JSON parse",
                "도구".equals(sseParsed.get("com.a")) && "게임".equals(sseParsed.get("com.b")),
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

        check("Gemini default model preset is gemini-3.5-flash-lite",
                "gemini-3.5-flash-lite".equals(AiClient.PROVIDER_MODELS[0])
                        && "https://generativelanguage.googleapis.com/v1beta/openai".equals(AiClient.PROVIDER_BASES[0]),
                "gemini preset mismatch: " + AiClient.PROVIDER_MODELS[0]);

        check("Preferred reasoning effort minimal for gemini-3.5-flash-lite",
                "minimal".equals(AiClient.preferredReasoningEffort(
                        "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-3.5-flash-lite"))
                        && "minimal".equals(AiClient.preferredReasoningEffort(
                        "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-3.1-flash-lite"))
                        && "low".equals(AiClient.preferredReasoningEffort(
                        "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-3.8-flash"))
                        && AiClient.preferredReasoningEffort("https://api.deepseek.com/v1", "deepseek-chat") == null,
                "reasoning effort mismatch");

        String multiPrompt = AiClient.buildPrompt(Arrays.asList("배달", "쇼핑·결제"), "", Collections.singletonList(sampleItem));
        check("AI prompt encourages fine-grained multi-tag classification in Korean",
                multiPrompt.contains("세분화 우선") && multiPrompt.contains("중복 허용") && multiPrompt.contains("카카오페이")
                        && !multiPrompt.contains("기타"),
                multiPrompt);

        String multiRaw = "<think>fake {\"x\":[\"y\"]}</think>\n```json\n"
                + "{\"com.tb\":[\"배달\",\"쇼핑·결제\",\"기타\",\"배달\"],"
                + "\"com.str\":\"배달,쇼핑·결제\","
                + "\"com.cap\":[\"A\",\"B\",\"C\",\"D\"],"
                + "\"com.bad\":[\"전체\",null,\"工具系统\"]}\n```";
        Map<String, List<String>> multiParsed = AiClient.parseMultiCategoryResponse(multiRaw);
        check("parseMultiCategoryResponse array + dedup + reject 기타",
                Arrays.asList("배달", "쇼핑·결제").equals(multiParsed.get("com.tb")),
                String.valueOf(multiParsed.get("com.tb")));
        check("parseMultiCategoryResponse comma string fallback",
                Arrays.asList("배달", "쇼핑·결제").equals(multiParsed.get("com.str")),
                String.valueOf(multiParsed.get("com.str")));
        check("parseMultiCategoryResponse caps at 3 tags",
                Arrays.asList("A", "B", "C").equals(multiParsed.get("com.cap")),
                String.valueOf(multiParsed.get("com.cap")));
        check("parseMultiCategoryResponse filters reserved/null and normalizes",
                Collections.singletonList("도구").equals(multiParsed.get("com.bad")),
                String.valueOf(multiParsed.get("com.bad")));

        System.out.println("=== Misclassification Fixes & Hints ===");
        check("Kromite -> 브라우저", "브라우저".equals(engine.categorizePrimary("Kromite", "org.cromite.kromite")),
                engine.categorizePrimary("Kromite", "org.cromite.kromite"));
        check("Lindo -> IT·커뮤니티", "IT·커뮤니티".equals(engine.categorizePrimary("Lindo", "com.lucaslus.lindo")),
                engine.categorizePrimary("Lindo", "com.lucaslus.lindo"));
        check("Eta Flat -> AI·생산성", "AI·생산성".equals(engine.categorizePrimary("Eta Flat", "dev.zhengnan.etaflat")),
                engine.categorizePrimary("Eta Flat", "dev.zhengnan.etaflat"));
        List<String> chromeTags = engine.categorizeTags("Chrome", "com.android.chrome", null);
        check("Chrome -> [Google 앱, 브라우저]", chromeTags.equals(Arrays.asList("Google 앱", "브라우저")), chromeTags.toString());

        Map<String, List<String>> hints = new HashMap<>();
        hints.put(sampleItem.pkg, Collections.singletonList("소셜·메신저"));
        String hintPrompt = AiClient.buildPrompt(Arrays.asList("소셜·메신저", "브라우저"), "",
                Collections.singletonList(sampleItem), hints);
        check("AI prompt carries high-confidence 알려진 hint and anti-misclassification rules",
                hintPrompt.contains("|알려진:소셜·메신저") && hintPrompt.contains("Kromite")
                        && hintPrompt.contains("Eta Flat") && hintPrompt.contains("Lindo"),
                hintPrompt);

        System.out.println("=== Expanded Offline Rules ===");
        check("Clash Meta -> VPN·프록시",
                "VPN·프록시".equals(engine.categorizePrimary("Clash Meta", "com.github.metacubex.clash")),
                engine.categorizePrimary("Clash Meta", "com.github.metacubex.clash"));
        check("Bitwarden -> 비밀번호·보안",
                "비밀번호·보안".equals(engine.categorizePrimary("Bitwarden", "com.x8bit.bitwarden")),
                engine.categorizePrimary("Bitwarden", "com.x8bit.bitwarden"));
        check("Fennec -> 브라우저",
                "브라우저".equals(engine.categorizePrimary("Fennec", "org.mozilla.fennec_fdroid")),
                engine.categorizePrimary("Fennec", "org.mozilla.fennec_fdroid"));
        check("Noutube -> 영상·음악",
                "영상·음악".equals(engine.categorizePrimary("Noutube", "com.noutube.app")),
                engine.categorizePrimary("Noutube", "com.noutube.app"));
        check("Librera -> 업무·학습",
                "업무·학습".equals(engine.categorizePrimary("Librera", "com.foobnix.pro.pdf.reader")),
                engine.categorizePrimary("Librera", "com.foobnix.pro.pdf.reader"));
        check("Gopeed -> 도구",
                "도구".equals(engine.categorizePrimary("Gopeed", "com.gopeed.app")),
                engine.categorizePrimary("Gopeed", "com.gopeed.app"));

        check("Korean rule engine has 27 categories without 기타",
                engine.getCategoryCount() == 27 && !engine.getDefaultCategories().contains("기타")
                        && engine.getDefaultCategories().contains("도구")
                        && engine.getDefaultCategories().contains("시스템"),
                String.valueOf(engine.getCategoryCount()));
        check("isValidRulesJson accepts localized rules", RuleEngine.isValidRulesJson(rulesJson), "invalid");

        System.out.println("=== Batch Category Move (Multi-select) ===");
        Map<String, List<String>> batch = RuleEngine.buildBatchCategoryAssignments(
                Arrays.asList("com.kb.bank", "com.shinhan.sol", "com.kb.bank", "  ", null), "금융");
        check("batch assignment maps each unique valid package to the single target tag",
                batch.size() == 2
                        && Collections.singletonList("금융").equals(batch.get("com.kb.bank"))
                        && Collections.singletonList("금융").equals(batch.get("com.shinhan.sol")),
                String.valueOf(batch));
        check("batch assignment rejects reserved/retired/invalid categories",
                RuleEngine.buildBatchCategoryAssignments(Collections.singletonList("a.b"), "기타").isEmpty()
                        && RuleEngine.buildBatchCategoryAssignments(Collections.singletonList("a.b"), "전체").isEmpty()
                        && RuleEngine.buildBatchCategoryAssignments(Collections.singletonList("a.b"), "1234567890123").isEmpty()
                        && RuleEngine.buildBatchCategoryAssignments(Collections.singletonList("a.b"), null).isEmpty(),
                "invalid category accepted");
        check("batch move toast picks 으로 after final consonant",
                "5개 앱을 '금융'으로 이동했어요".equals(RuleEngine.formatBatchCategoryMoveToast(5, "금융")),
                RuleEngine.formatBatchCategoryMoveToast(5, "금융"));
        check("batch move toast picks 로 after vowel",
                "2개 앱을 '도구'로 이동했어요".equals(RuleEngine.formatBatchCategoryMoveToast(2, "도구")),
                RuleEngine.formatBatchCategoryMoveToast(2, "도구"));

        System.out.println("\nTOTAL: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
