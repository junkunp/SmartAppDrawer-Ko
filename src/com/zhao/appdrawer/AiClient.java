package com.zhao.appdrawer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.net.ssl.SSLException;

/**
 * Fast, transparent OpenAI-compatible AI client (v2.0.1):
 * - SSE streaming ("stream": true) with automatic fallback to non-streaming JSON
 * - Live status & partial-count progress listener (never appears frozen)
 * - Optional reasoning_effort="low" for Gemini OpenAI-compat endpoint (auto-dropped on HTTP 400)
 * - Tight timeouts (10s connect, 35s read/idle) & fails fast on unreachable hosts (no blind retries)
 * - Thread-safe concurrent cancel across multiple parallel batch connections
 * - Strips <think>...</think> tags & markdown fences + balanced JSON extractor + NULL guard
 */
public class AiClient {
    public interface ProgressListener {
        void onStatus(String status);
        default void onCharsReceived(int totalChars) {}
    }

    public static final String[] PROVIDER_NAMES = {
            "Gemini",
            "DeepSeek",
            "Qwen DashScope(알리바바)",
            "SiliconFlow(실리콘플로우)",
            "ModelScope(모델스코프)",
            "로컬 Ollama(키 불필요)",
            "사용자 지정 OpenAI 호환"
    };
    public static final String[] PROVIDER_BASES = {
            "https://generativelanguage.googleapis.com/v1beta/openai",
            "https://api.deepseek.com/v1",
            "https://dashscope.aliyuncs.com/compatible-mode/v1",
            "https://api.siliconflow.cn/v1",
            "https://api-inference.modelscope.cn/v1",
            "http://127.0.0.1:11434/v1",
            ""
    };
    public static final String[] PROVIDER_MODELS = {
            "gemini-3.5-flash-lite",
            "deepseek-chat",
            "qwen-turbo",
            "Qwen/Qwen2.5-7B-Instruct",
            "Qwen/Qwen2.5-7B-Instruct",
            "qwen2.5:7b",
            ""
    };

    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 35000;
    private static final int TEST_READ_TIMEOUT_MS = 15000;
    private static final int MAX_ATTEMPTS = 2;

    private volatile boolean cancelled;
    private final CopyOnWriteArrayList<HttpURLConnection> activeConns = new CopyOnWriteArrayList<>();

    public boolean isCancelled() { return cancelled; }

    public void resetCancel() { cancelled = false; }

    /**
     * Safe to call from UI thread: cancels flag and disconnects all in-flight batch connections off-thread.
     */
    public void cancelAsync() {
        cancelled = true;
        final HttpURLConnection[] snapshot = activeConns.toArray(new HttpURLConnection[0]);
        if (snapshot.length > 0) {
            new Thread(() -> {
                for (HttpURLConnection conn : snapshot) {
                    try { conn.disconnect(); } catch (Throwable ignored) {}
                }
            }, "ai-cancel").start();
        }
    }

    public static String buildChatUrl(String baseUrl) {
        String base = baseUrl == null ? "" : baseUrl.trim();
        if (base.endsWith("/chat/completions")) return base;
        return base.endsWith("/") ? base + "chat/completions" : base + "/chat/completions";
    }

    public static boolean isGeminiOpenAiEndpoint(String baseUrl) {
        return baseUrl != null && baseUrl.toLowerCase(Locale.ROOT).contains("generativelanguage.googleapis.com");
    }

    public static boolean shouldRetryOnException(Throwable t) {
        if (t instanceof ConnectException
                || t instanceof UnknownHostException
                || t instanceof NoRouteToHostException
                || t instanceof SSLException) {
            return false;
        }
        return t instanceof SocketTimeoutException || t instanceof IOException;
    }

    private static final int MAX_TAGS_PER_APP = 3;

    public static String buildPrompt(List<String> knownCategories, String userInstruction, List<AppItem> batch) {
        return buildPrompt(knownCategories, userInstruction, batch, null);
    }

    public static String buildPrompt(List<String> knownCategories, String userInstruction,
                                     List<AppItem> batch, Map<String, List<String>> ruleHints) {
        StringBuilder cats = new StringBuilder();
        for (String c : knownCategories) {
            if (cats.length() > 0) cats.append("、");
            cats.append(c);
        }
        StringBuilder list = new StringBuilder();
        for (AppItem a : batch) {
            list.append(a.pkg).append('|').append(a.label);
            if (ruleHints != null) {
                List<String> h = ruleHints.get(a.pkg);
                if (h != null && !h.isEmpty()) {
                    list.append("|알려진:");
                    for (int i = 0; i < h.size(); i++) {
                        if (i > 0) list.append('、');
                        list.append(h.get(i));
                    }
                }
            }
            list.append('\n');
        }
        StringBuilder sb = new StringBuilder();
        sb.append("당신은 「완벽주의 성향의 게으른 사용자」를 위한 안드로이드 앱 정밀 분류 도우미입니다.\n");
        sb.append("1.세분화 우선: 분류를 아끼려고 용도가 다른 앱을 「생활서비스」「도구」 같은 잡탕 분류에 밀어 넣지 마세요. ");
        sb.append("앱이 1~2개뿐이어도 용도가 분명하면 정확한 세부 분류를 새로 만드세요(2~4글자 권장. 예: 배달, 외식·카페, 장보기·마트, 택배·배송, 공공·행정, 통신·공과금, 운동·건강, 취업·구인, 부동산·주거, 브라우저, 날씨, 클라우드, 독서, 예매, 차량제어, IT·커뮤니티, VPN·프록시, 비밀번호·보안, 가계부, 주식·펀드 등).\n");
        sb.append("2.중복 허용(한 앱에 여러 분류): 여러 상황에 걸치면 1~3개 태그를 반환하고 가장 핵심적인 것을 1번째에 두세요. 예: 카카오페이→[\"쇼핑·결제\",\"금융·은행\"], 카카오맵→[\"지도·교통\"], 네이버 지도→[\"지도·교통\"], Google Maps→[\"Google 앱\",\"지도·교통\"], 쿠팡→[\"쇼핑·결제\"]。\n");
        sb.append("3.의미가 같으면 기존 분류명을 재사용해 동의어가 갈라지지 않게 하세요(이미 「배달」이 있으면 「배달앱」을 새로 만들지 말고, 이미 「운동·건강」이 있으면 「건강」을 새로 만들지 말고, 이미 「쇼핑·결제」가 있으면 「쇼핑」을 새로 만들지 마세요).\n");
        sb.append("4.오류 교정 규칙: 어떤 줄에 「알려진:...」이 붙어 있으면 그 핵심 태그를 유지하세요(보조 태그만 추가 가능). 특히 쇼핑 성격의 하위 앱은 쇼핑으로(영상 아님), Kromite/Cromite는 브라우저(독서 아님), Lindo는 LINUX DO 커뮤니티 클라이언트(독서 아님), Eta Flat은 AI 도우미(런처 꾸미기/아이콘팩 아님)입니다.\n");
        sb.append("기존 분류(딱 맞을 때만 재사용, 안 맞으면 과감히 새로 만드세요): ").append(cats).append(".\n");
        String inst = userInstruction == null ? "" : userInstruction.trim();
        if (!inst.isEmpty()) {
            sb.append("사용자 요청(최우선): ").append(inst).append(".\n");
        }
        sb.append("JSON 객체 {\"패키지명\":[\"분류1\",\"분류2\"]} 만 반환하세요. 분류명은 6글자 이하(최대 12글자), 설명/사고/코드블록 없이:\n").append(list);
        return sb.toString();
    }

    public static String preferredReasoningEffort(String baseUrl, String model) {
        if (!isGeminiOpenAiEndpoint(baseUrl)) return null;
        if (model != null) {
            String lower = model.toLowerCase(Locale.ROOT);
            if (lower.contains("3.5-flash-lite") || lower.contains("3.1-flash-lite")) {
                return "minimal";
            }
        }
        return "low";
    }

    public Map<String, List<String>> classifyBatch(
            String baseUrl,
            String model,
            String apiKey,
            List<String> knownCategories,
            String userInstruction,
            boolean useJsonMode,
            List<AppItem> batch,
            ProgressListener listener
    ) throws Exception {
        return classifyBatch(baseUrl, model, apiKey, knownCategories, userInstruction, useJsonMode, batch, null, listener);
    }

    public Map<String, List<String>> classifyBatch(
            String baseUrl,
            String model,
            String apiKey,
            List<String> knownCategories,
            String userInstruction,
            boolean useJsonMode,
            List<AppItem> batch,
            Map<String, List<String>> ruleHints,
            ProgressListener listener
    ) throws Exception {
        String prompt = buildPrompt(knownCategories, userInstruction, batch, ruleHints);
        String effort = preferredReasoningEffort(baseUrl, model);
        String content = sendWithRetry(baseUrl, model, apiKey, prompt, useJsonMode,
                true, effort, READ_TIMEOUT_MS, MAX_ATTEMPTS, listener);
        return parseMultiCategoryResponse(content);
    }

    public String testConnection(String baseUrl, String model, String apiKey) throws Exception {
        return diagnoseConnection(baseUrl, model, apiKey, false, null);
    }

    /**
     * Multi-stage diagnostic tester that pinpoints DNS vs TCP vs HTTP/Auth vs Model latency
     * without ever hanging silently on blackholed hosts or DNS timeouts.
     */
    public String diagnoseConnection(String baseUrl, String model, String apiKey,
                                     boolean vpnActive, ProgressListener listener) {
        StringBuilder report = new StringBuilder();
        String chatUrl = buildChatUrl(baseUrl);
        report.append("VPN 상태: ").append(vpnActive ? "VPN 감지됨" : "VPN 미감지").append('\n');

        URL parsed;
        try {
            parsed = new URL(chatUrl);
        } catch (Exception e) {
            return report.append("× 인터페이스 주소가 올바르지 않습니다: ").append(chatUrl).toString();
        }
        String host = parsed.getHost();
        int port = parsed.getPort() > 0 ? parsed.getPort() : ("https".equalsIgnoreCase(parsed.getProtocol()) ? 443 : 80);

        // Stage 1: DNS resolution (hard 4s cap because bionic DNS ignores HttpURLConnection timeout)
        if (listener != null) listener.onStatus("DNS 조회 중");
        long tDns = System.currentTimeMillis();
        java.net.InetAddress[] addrs;
        java.util.concurrent.ExecutorService dnsPool = java.util.concurrent.Executors.newSingleThreadExecutor();
        try {
            java.util.concurrent.Future<java.net.InetAddress[]> f =
                    dnsPool.submit(() -> java.net.InetAddress.getAllByName(host));
            addrs = f.get(4, java.util.concurrent.TimeUnit.SECONDS);
            long dnsMs = System.currentTimeMillis() - tDns;
            String firstIp = (addrs != null && addrs.length > 0) ? addrs[0].getHostAddress() : "?";
            report.append("✓ DNS 조회: ").append(firstIp).append(" (").append(dnsMs).append("ms)\n");
        } catch (java.util.concurrent.TimeoutException e) {
            return report.append("× DNS 조회 시간 초과(>4s): ").append(host)
                    .append("\n\n").append(endpointHint(baseUrl)).toString();
        } catch (Throwable e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            return report.append("× DNS 조회 실패: ").append(cause.getMessage())
                    .append("\n\n").append(endpointHint(baseUrl)).toString();
        } finally {
            dnsPool.shutdownNow();
        }

        // Stage 2: TCP reachability (hard 5s cap; local TUN VPN may ACK in 1ms)
        if (listener != null) listener.onStatus("TCP 연결 " + port);
        long tTcp = System.currentTimeMillis();
        try (java.net.Socket sock = new java.net.Socket()) {
            sock.connect(new java.net.InetSocketAddress(addrs[0], port), 5000);
            long tcpMs = System.currentTimeMillis() - tTcp;
            report.append("✓ TCP ").append(port).append(" 연결됨(").append(tcpMs).append("ms)\n");
        } catch (Throwable e) {
            long tcpMs = System.currentTimeMillis() - tTcp;
            return report.append("× TCP ").append(port).append(" 연결 실패(").append(tcpMs).append("ms): ")
                    .append(e.getClass().getSimpleName()).append(" - ").append(e.getMessage())
                    .append("\n안내: 도메인은 조회되지만 포트 연결이 안 되는 경우, 보통 네트워크 차단이나 프록시가 이 앱을 거치지 않는 상태입니다.")
                    .append("\n\n").append(endpointHint(baseUrl)).toString();
        }

        // Stage 2b: Real TLS handshake (proves VPN proxy node actually forwards traffic to host!)
        if ("https".equalsIgnoreCase(parsed.getProtocol())) {
            if (listener != null) listener.onStatus("TLS 핸드셰이크 중");
            long tTls = System.currentTimeMillis();
            try (java.net.Socket raw = new java.net.Socket()) {
                raw.connect(new java.net.InetSocketAddress(addrs[0], port), 5000);
                raw.setSoTimeout(6000);
                javax.net.ssl.SSLSocketFactory factory =
                        (javax.net.ssl.SSLSocketFactory) javax.net.ssl.SSLSocketFactory.getDefault();
                try (javax.net.ssl.SSLSocket ssl =
                             (javax.net.ssl.SSLSocket) factory.createSocket(raw, host, port, true)) {
                    ssl.setSoTimeout(6000);
                    javax.net.ssl.SSLParameters sp = ssl.getSSLParameters();
                    sp.setServerNames(java.util.Collections.singletonList(new javax.net.ssl.SNIHostName(host)));
                    ssl.setSSLParameters(sp);
                    ssl.startHandshake();
                    long tlsMs = System.currentTimeMillis() - tTls;
                    report.append("✓ TLS 핸드셰이크 성공(").append(tlsMs).append("ms, ")
                            .append(ssl.getSession().getProtocol()).append("）\n");
                }
            } catch (Throwable e) {
                long tlsMs = System.currentTimeMillis() - tTls;
                return report.append("× TLS 핸드셰이크 실패(").append(tlsMs).append("ms): ")
                        .append(e.getClass().getSimpleName()).append(" - ").append(e.getMessage())
                        .append("\n안내: TCP 1ms 응답은 로컬 VPN이 연결만 가로챈 것이고 원격 노드가 ").append(host)
                        .append(" 와(과) 암호화 핸드셰이크를 완료하지 못한 것입니다. VPN 노드를 바꾸거나 분할 터널 규칙을 확인하세요!")
                        .toString();
            }
        }

        // Stage 2c: Lightweight HTTP GET probe (verifies server RTT independently of model inference)
        if (listener != null) listener.onStatus("HTTP 응답 확인 중");
        String probeUrl = isGeminiOpenAiEndpoint(baseUrl)
                ? "https://generativelanguage.googleapis.com/v1beta/models"
                : (baseUrl.endsWith("/") ? baseUrl + "models" : baseUrl + "/models");
        long tHttp = System.currentTimeMillis();
        HttpURLConnection probeConn = null;
        try {
            probeConn = (HttpURLConnection) new URL(probeUrl).openConnection();
            probeConn.setRequestMethod("GET");
            probeConn.setConnectTimeout(6000);
            probeConn.setReadTimeout(6000);
            probeConn.setRequestProperty("Connection", "close");
            if (isGeminiOpenAiEndpoint(baseUrl) && apiKey != null && !apiKey.trim().isEmpty()) {
                probeConn.setRequestProperty("x-goog-api-key", apiKey.trim());
            } else if (apiKey != null && !apiKey.trim().isEmpty()) {
                probeConn.setRequestProperty("Authorization", "Bearer " + apiKey.trim());
            }
            int code = probeConn.getResponseCode();
            long httpMs = System.currentTimeMillis() - tHttp;
            report.append("✓ HTTP 왕복 정상(").append(httpMs).append("ms, 상태 ").append(code).append(")\n");
        } catch (Throwable e) {
            long httpMs = System.currentTimeMillis() - tHttp;
            report.append("! HTTP 확인 이상(").append(httpMs).append("ms): ")
                    .append(e.getClass().getSimpleName()).append(" - ").append(e.getMessage()).append('\n');
        } finally {
            if (probeConn != null) try { probeConn.disconnect(); } catch (Throwable ignored) {}
        }

        // Stage 3: Actual HTTP API POST (single attempt, 20s read timeout, no temperature for Gemini 3+)
        if (listener != null) listener.onStatus("모델 응답 대기 중");
        long tApi = System.currentTimeMillis();
        try {
            String effort = preferredReasoningEffort(baseUrl, model);
            String resp = sendWithRetry(baseUrl, model, apiKey, "OK라고만 답하세요", false,
                    false, effort, 20000, 1, null);
            long apiMs = System.currentTimeMillis() - tApi;
            String clean = stripThinkingAndFences(resp);
            if (clean.length() > 40) clean = clean.substring(0, 40) + "…";
            report.append("✓ 모델 응답 성공(").append(apiMs).append("ms): ").append(clean);
            return report.toString();
        } catch (Throwable e) {
            long apiMs = System.currentTimeMillis() - tApi;
            return report.append("× 모델 호출 실패(").append(apiMs).append("ms): ")
                    .append(e.getClass().getSimpleName()).append(" - ")
                    .append(e.getMessage() != null ? e.getMessage() : "").toString();
        }
    }

    private String sendWithRetry(String baseUrl, String model, String apiKey,
                                 String prompt, boolean tryJsonMode, boolean tryStream,
                                 String initialReasoningEffort, int readTimeoutMs, int maxAttempts,
                                 ProgressListener listener) throws Exception {
        String url = buildChatUrl(baseUrl);
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            throw new Exception("인터페이스 주소는 https:// 또는 http://로 시작해야 합니다");
        }

        boolean jsonMode = tryJsonMode;
        boolean stream = tryStream;
        String reasoningEffort = initialReasoningEffort;
        Exception lastErr = null;

        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            if (cancelled) throw new IOException("취소됨");
            try {
                if (listener != null) {
                    listener.onStatus(attempt == 0
                            ? (stream ? "인터페이스 연결 중(스트리밍)…" : "인터페이스 연결 중…")
                            : "재시도 중(" + (attempt + 1) + "번째)…");
                }
                return sendOnce(url, model, apiKey, prompt, jsonMode, stream, reasoningEffort, readTimeoutMs, listener);
            } catch (HttpStatusException e) {
                lastErr = e;
                if (e.code == 400) {
                    if (reasoningEffort != null && (e.bodyLower.contains("reasoning_effort") || e.bodyLower.contains("thinking"))) {
                        reasoningEffort = null;
                        attempt--;
                        continue;
                    }
                    if (jsonMode && e.bodyLower.contains("response_format")) {
                        jsonMode = false;
                        attempt--;
                        continue;
                    }
                    if (stream && e.bodyLower.contains("stream")) {
                        stream = false;
                        attempt--;
                        continue;
                    }
                }
                if (e.code == 429 || e.code == 500 || e.code == 502 || e.code == 503 || e.code == 504) {
                    if (attempt + 1 < maxAttempts) {
                        if (listener != null) listener.onStatus("서비스 제공자 HTTP " + e.code + " 응답, 2초 후 재시도…");
                        sleepBackoff(attempt);
                        continue;
                    }
                }
                throw e;
            } catch (SocketTimeoutException e) {
                lastErr = e;
                if (stream && attempt == 0 && maxAttempts > 1) {
                    // Some proxies buffer SSE streams; fallback to non-streaming once on timeout
                    stream = false;
                    if (listener != null) listener.onStatus("스트리밍 응답 시간 초과, 일반 모드로 재시도…");
                    continue;
                }
                if (attempt + 1 < maxAttempts) {
                    if (listener != null) listener.onStatus("응답 시간 초과, 재시도 중…");
                    sleepBackoff(attempt);
                    continue;
                }
                throw new Exception("요청 시간 초과(" + (readTimeoutMs / 1000) + "초 동안 응답 없음). " + endpointHint(baseUrl));
            } catch (IOException e) {
                if (cancelled) throw e;
                lastErr = e;
                if (!shouldRetryOnException(e)) {
                    throw new Exception("서비스 제공자에 연결할 수 없습니다: " + e.getMessage() + ". " + endpointHint(baseUrl));
                }
                if (attempt + 1 < maxAttempts) {
                    if (listener != null) listener.onStatus("네트워크 불안정, 2초 후 재시도…");
                    sleepBackoff(attempt);
                    continue;
                }
                throw new Exception("네트워크 오류: " + e.getMessage() + ". " + endpointHint(baseUrl));
            }
        }
        throw lastErr != null ? lastErr : new Exception("요청 실패");
    }

    private String endpointHint(String baseUrl) {
        if (isGeminiOpenAiEndpoint(baseUrl)) {
            return "네트워크 환경에 따라 프록시가 이 앱을 거치는지 확인하거나, DeepSeek / Qwen DashScope / SiliconFlow 등 다른 제공자를 시도해 보세요.";
        }
        if (baseUrl != null && (baseUrl.contains("127.0.0.1") || baseUrl.contains("localhost"))) {
            return "로컬 Ollama 서비스가 실행 중인지 확인하세요.";
        }
        return "네트워크나 인터페이스 주소를 확인하고, 설정의 「연결 테스트」로 점검해 보세요.";
    }

    private String sendOnce(String urlStr, String model, String apiKey, String prompt,
                            boolean jsonMode, boolean stream, String reasoningEffort,
                            int readTimeoutMs, ProgressListener listener) throws Exception {
        JSONObject payload = new JSONObject();
        payload.put("model", model);
        // Gemini 3+ docs recommend leaving temperature unset (default 1.0); <1.0 can cause loops/latency spikes.
        if (!isGeminiOpenAiEndpoint(urlStr)) {
            payload.put("temperature", 0.1);
        }
        if (stream) {
            payload.put("stream", true);
        }
        if (reasoningEffort != null && !reasoningEffort.isEmpty()) {
            payload.put("reasoning_effort", reasoningEffort);
        }
        if (jsonMode) {
            JSONObject fmt = new JSONObject();
            fmt.put("type", "json_object");
            payload.put("response_format", fmt);
        }
        JSONArray messages = new JSONArray();
        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", prompt);
        messages.put(userMsg);
        payload.put("messages", messages);

        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            activeConns.add(conn);
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(readTimeoutMs);
            conn.setDoOutput(true);
            conn.setRequestProperty("Connection", "close");
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            if (stream) {
                conn.setRequestProperty("Accept", "text/event-stream, application/json");
            }
            if (apiKey != null && !apiKey.trim().isEmpty()) {
                conn.setRequestProperty("Authorization", "Bearer " + apiKey.trim());
            }
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload.toString().getBytes(StandardCharsets.UTF_8));
            }
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                String body = readAll(conn.getErrorStream());
                String compact = body.replaceAll("\\s+", " ");
                if (compact.length() > 220) compact = compact.substring(0, 220);
                throw new HttpStatusException(code, compact);
            }
            String contentType = conn.getContentType();
            boolean isSse = contentType != null && contentType.toLowerCase(Locale.ROOT).contains("text/event-stream");
            if (stream && isSse) {
                return readSseStream(conn.getInputStream(), listener);
            }
            String body = readAll(conn.getInputStream());
            // Some endpoints send SSE lines without setting text/event-stream header
            if (body.trim().startsWith("data:")) {
                return parseSsePayloadText(body);
            }
            JSONObject root = new JSONObject(body);
            JSONArray choices = root.getJSONArray("choices");
            JSONObject msg = choices.getJSONObject(0).getJSONObject("message");
            return msg.optString("content", "");
        } finally {
            if (conn != null) {
                activeConns.remove(conn);
                try { conn.disconnect(); } catch (Throwable ignored) {}
            }
        }
    }

    private String readSseStream(InputStream is, ProgressListener listener) throws IOException {
        if (is == null) return "";
        StringBuilder content = new StringBuilder();
        int totalChars = 0;
        long lastNotify = 0;
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (cancelled) throw new IOException("취소됨");
                String piece = extractSseDelta(line);
                if (piece == null) continue;
                if (DONE_SENTINEL.equals(piece)) break;
                content.append(piece);
                totalChars += piece.length();
                if (listener != null) {
                    long now = System.currentTimeMillis();
                    if (now - lastNotify > 250) {
                        lastNotify = now;
                        listener.onCharsReceived(totalChars);
                    }
                }
            }
        }
        return content.toString();
    }

    private static final String DONE_SENTINEL = "\u0000__SSE_DONE__\u0000";

    public static String parseSsePayloadText(String raw) {
        StringBuilder sb = new StringBuilder();
        for (String line : raw.split("\\r?\\n")) {
            String piece = extractSseDelta(line);
            if (piece == null) continue;
            if (DONE_SENTINEL.equals(piece)) break;
            sb.append(piece);
        }
        return sb.toString();
    }

    public static String extractSseDelta(String line) {
        if (line == null) return null;
        String trimmed = line.trim();
        if (!trimmed.startsWith("data:")) return null;
        String data = trimmed.substring(5).trim();
        if (data.isEmpty()) return null;
        if ("[DONE]".equals(data)) return DONE_SENTINEL;
        try {
            JSONObject obj = new JSONObject(data);
            JSONArray choices = obj.optJSONArray("choices");
            if (choices == null || choices.length() == 0) return null;
            JSONObject c0 = choices.optJSONObject(0);
            if (c0 == null) return null;
            JSONObject delta = c0.optJSONObject("delta");
            if (delta != null && !delta.isNull("content")) {
                return delta.optString("content", "");
            }
            JSONObject msg = c0.optJSONObject("message");
            if (msg != null && !msg.isNull("content")) {
                return msg.optString("content", "");
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private void sleepBackoff(int attempt) throws InterruptedException {
        long ms = Math.min(4000L, (long) Math.pow(2, attempt) * 1500L);
        for (long elapsed = 0; elapsed < ms; elapsed += 200L) {
            if (cancelled) throw new InterruptedException("취소됨");
            Thread.sleep(Math.min(200L, ms - elapsed));
        }
    }

    private static String readAll(InputStream is) throws IOException {
        if (is == null) return "";
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        }
    }

    // ---- Pure, JVM-testable response parsing helpers ----

    public static String stripThinkingAndFences(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("(?is)<think>.*?</think>", "");
        int openThink = s.toLowerCase(Locale.ROOT).indexOf("<think>");
        if (openThink >= 0) {
            int closeBrace = s.lastIndexOf('}');
            if (closeBrace < openThink) {
                s = s.substring(0, openThink);
            }
        }
        return s.replaceAll("(?i)```json\\s*", "").replace("```", "").trim();
    }

    public static String extractBalancedJsonObject(String text) {
        if (text == null) return null;
        int n = text.length();
        for (int start = 0; start < n; start++) {
            if (text.charAt(start) != '{') continue;
            int depth = 0;
            boolean inStr = false;
            boolean escape = false;
            for (int i = start; i < n; i++) {
                char c = text.charAt(i);
                if (inStr) {
                    if (escape) {
                        escape = false;
                    } else if (c == '\\') {
                        escape = true;
                    } else if (c == '"') {
                        inStr = false;
                    }
                } else {
                    if (c == '"') {
                        inStr = true;
                    } else if (c == '{') {
                        depth++;
                    } else if (c == '}') {
                        depth--;
                        if (depth == 0) {
                            return text.substring(start, i + 1);
                        }
                    }
                }
            }
        }
        return null;
    }

    public static Map<String, List<String>> parseMultiCategoryResponse(String rawContent) throws Exception {
        String cleaned = stripThinkingAndFences(rawContent);
        String jsonStr = extractBalancedJsonObject(cleaned);
        if (jsonStr == null) {
            throw new Exception("AI 응답을 JSON 객체로 해석할 수 없습니다. 다시 시도해 주세요");
        }
        JSONObject obj = new JSONObject(jsonStr);
        Map<String, List<String>> out = new LinkedHashMap<>();
        JSONArray names = obj.names();
        if (names != null) {
            for (int i = 0; i < names.length(); i++) {
                String pkg = names.getString(i);
                if (obj.isNull(pkg)) continue;
                Set<String> clean = new LinkedHashSet<>();
                JSONArray arr = obj.optJSONArray(pkg);
                if (arr != null) {
                    for (int j = 0; j < arr.length(); j++) {
                        if (arr.isNull(j)) continue;
                        addNormalizedTag(clean, arr.optString(j, ""));
                    }
                } else {
                    String single = obj.optString(pkg, "");
                    // Gracefully handle models that ignore array format and emit "外卖,购物支付" or "外卖 / 购物支付"
                    for (String part : single.split("[,，、;/|]")) {
                        addNormalizedTag(clean, part);
                    }
                }
                if (clean.size() > 1) {
                    // Generic single-word categories stay only when they are the sole tag.
                    clean.remove(RuleEngine.CAT_FALLBACK);
                }
                if (!clean.isEmpty()) {
                    List<String> limited = new ArrayList<>();
                    for (String t : clean) {
                        limited.add(t);
                        if (limited.size() >= MAX_TAGS_PER_APP) break;
                    }
                    out.put(pkg, limited);
                }
            }
        }
        return out;
    }

    private static void addNormalizedTag(Set<String> out, String raw) {
        String val = RuleEngine.normalizeCategory(raw);
        if (val != null && RuleEngine.isValidCategory(val)) {
            out.add(val);
        }
    }

    public static Map<String, String> parseCategoryResponse(String rawContent) throws Exception {
        Map<String, List<String>> multi = parseMultiCategoryResponse(rawContent);
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> e : multi.entrySet()) {
            if (!e.getValue().isEmpty()) {
                out.put(e.getKey(), e.getValue().get(0));
            }
        }
        return out;
    }

    private static final class HttpStatusException extends Exception {
        final int code;
        final String bodyLower;
        HttpStatusException(int code, String compactBody) {
            super("서비스 제공자 HTTP " + code + (compactBody.isEmpty() ? "" : ": " + compactBody));
            this.code = code;
            this.bodyLower = compactBody.toLowerCase(Locale.ROOT);
        }
    }
}
