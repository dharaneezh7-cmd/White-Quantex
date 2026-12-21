package com.whitequantex.market.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class LiveStockMarketService {

    private static final long CACHE_TTL_MS = 1000L;
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";

    public static final List<String> DEFAULT_INDIAN_STOCKS = List.of(
            "RELIANCE.NS", "TCS.NS", "HDFCBANK.NS", "INFY.NS", "ICICIBANK.NS", "HINDUNILVR.NS",
            "SBIN.NS", "BHARTIARTL.NS", "ITC.NS", "KOTAKBANK.NS", "LT.NS", "AXISBANK.NS",
            "BAJFINANCE.NS", "ASIANPAINT.NS", "MARUTI.NS", "SUNPHARMA.NS", "TITAN.NS", "WIPRO.NS",
            "ULTRACEMCO.NS", "NESTLEIND.NS", "TATAMOTORS.NS", "NTPC.NS", "POWERGRID.NS", "M&M.NS",
            "HCLTECH.NS", "TECHM.NS", "TATASTEEL.NS", "JSWSTEEL.NS", "ONGC.NS", "COALINDIA.NS",
            "DRREDDY.NS", "CIPLA.NS", "ADANIENT.NS", "ADANIPORTS.NS", "BAJAJFINSV.NS", "BAJAJ-AUTO.NS",
            "HEROMOTOCO.NS", "EICHERMOT.NS", "GRASIM.NS", "HINDALCO.NS", "INDUSINDBK.NS", "BRITANNIA.NS",
            "APOLLOHOSP.NS", "DIVISLAB.NS", "BPCL.NS", "TATACONSUM.NS", "SBILIFE.NS", "HDFCLIFE.NS",
            "LTIM.NS", "TRENT.NS"
    );

    public static final List<String> DEFAULT_US_STOCKS = List.of(
            "AAPL", "MSFT", "NVDA", "GOOGL", "AMZN", "META",
            "TSLA", "BRK-B", "AVGO", "JPM", "V", "MA",
            "WMT", "LLY", "UNH", "XOM", "JNJ", "PG",
            "HD", "COST", "ORCL", "CRM", "ADBE", "NFLX",
            "AMD", "INTC", "QCOM", "TXN", "CSCO", "IBM",
            "PYPL", "UBER", "DIS", "KO", "PEP", "MCD",
            "NKE", "SBUX", "BA", "CAT", "GS", "MS",
            "BAC", "C", "PLTR", "COIN", "SNOW", "SHOP",
            "ABNB", "SQ"
    );

    public static final List<String> DEFAULT_ALL_STOCKS = buildAllMarketSymbols();

    private static List<String> buildAllMarketSymbols() {
        List<String> combined = new ArrayList<>();
        int max = Math.max(DEFAULT_INDIAN_STOCKS.size(), DEFAULT_US_STOCKS.size());
        for (int i = 0; i < max; i++) {
            if (i < DEFAULT_INDIAN_STOCKS.size()) combined.add(DEFAULT_INDIAN_STOCKS.get(i));
            if (i < DEFAULT_US_STOCKS.size()) combined.add(DEFAULT_US_STOCKS.get(i));
        }
        return List.copyOf(combined);
    }

    private final ObjectMapper objectMapper;

    @Value("${twelvedata.api-key:}")
    private String configuredApiKey;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private record CacheEntry<T>(T payload, long expiresAt) {}
    private record YahooAuth(String cookie, String crumb, long expiresAt) {}
    private record Candle(String timestamp, double open, double high, double low, double close, long volume) {}
    private record CandleResult(String source, List<Candle> candles) {}
    private record StockProfileMeta(String sector, String logoUrl) {}

    private final Map<String, CacheEntry<Map<String, Object>>> quoteCache = new ConcurrentHashMap<>();
    private final Map<String, CompletableFuture<Map<String, Object>>> inFlightRequests = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Object>> lastKnownQuotes = new ConcurrentHashMap<>();
    private final Map<String, CacheEntry<Map<String, Object>>> historyCache = new ConcurrentHashMap<>();
    private final Map<String, CacheEntry<Map<String, Object>>> detailsCache = new ConcurrentHashMap<>();
    private final Map<String, StockProfileMeta> profileCache = new ConcurrentHashMap<>();

    private volatile YahooAuth yahooAuthCache = new YahooAuth("", "", 0L);
    private final Object yahooAuthLock = new Object();

    public String getTwelveDataApiKey() {
        if (configuredApiKey != null && !configuredApiKey.isBlank()) {
            return configuredApiKey.trim();
        }
        String env = System.getenv("TWELVE_DATA_API_KEY");
        return env != null ? env.trim() : "";
    }

    private String normalizeSymbol(String raw) {
        return raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
    }

    private String mapToTwelveDataSymbol(String symbol) {
        String sym = normalizeSymbol(symbol);
        if (sym.isEmpty() || sym.contains(":")) return sym;
        if (sym.endsWith(".NS")) return sym.substring(0, sym.length() - 3) + ":NSE";
        if (sym.endsWith(".BO")) return sym.substring(0, sym.length() - 3) + ":BSE";
        return sym + ":NSE";
    }

    private String encode(String val) {
        return URLEncoder.encode(val, StandardCharsets.UTF_8);
    }

    private JsonNode fetchJson(String url, Map<String, String> extraHeaders) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(6))
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .GET();
        if (extraHeaders != null) {
            extraHeaders.forEach(builder::header);
        }
        HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new RuntimeException("HTTP " + response.statusCode() + " from " + url);
        }
        return objectMapper.readTree(response.body());
    }

    private double round2(double v) {
        return Double.isFinite(v) ? Math.round(v * 100.0) / 100.0 : 0.0;
    }

    private double round3(double v) {
        return Double.isFinite(v) ? Math.round(v * 1000.0) / 1000.0 : 0.0;
    }

    private Map<String, Object> formatTwelveDataQuote(JsonNode raw, String requestedSymbol) {
        if (raw == null || raw.isMissingNode() || "error".equalsIgnoreCase(raw.path("status").asText())) {
            return null;
        }
        String sym = raw.path("symbol").asText("");
        if (sym.isEmpty()) return null;

        double price = raw.hasNonNull("close") ? raw.path("close").asDouble(0) : raw.path("price").asDouble(0);
        if (price <= 0) return null;
        double prevClose = raw.hasNonNull("previous_close") ? raw.path("previous_close").asDouble(price) : price;
        double change = raw.hasNonNull("change") ? raw.path("change").asDouble(price - prevClose) : (price - prevClose);
        double changePct = raw.hasNonNull("percent_change")
                ? raw.path("percent_change").asDouble(0)
                : (prevClose > 0 ? (change / prevClose) * 100.0 : 0.0);

        JsonNode fiftyTwo = raw.path("fifty_two_week");
        String outSym = !requestedSymbol.isEmpty() ? requestedSymbol : sym;
        String displaySym = outSym.replaceAll("\\.(NS|BO)$", "");

        Map<String, Object> quote = new LinkedHashMap<>();
        quote.put("symbol", outSym);
        quote.put("displaySymbol", displaySym);
        quote.put("name", raw.path("name").asText(outSym));
        quote.put("exchange", raw.path("exchange").asText("NSE"));
        quote.put("currency", raw.path("currency").asText("INR"));
        quote.put("price", round2(price));
        quote.put("previousClose", round2(prevClose));
        quote.put("change", round2(change));
        quote.put("changePercent", round2(changePct));
        quote.put("open", round2(raw.path("open").asDouble(price)));
        quote.put("high", round2(raw.path("high").asDouble(price)));
        quote.put("low", round2(raw.path("low").asDouble(price)));
        quote.put("high52w", round2(fiftyTwo.path("high").asDouble(raw.path("high").asDouble(price))));
        quote.put("low52w", round2(fiftyTwo.path("low").asDouble(raw.path("low").asDouble(price))));
        quote.put("volume", raw.path("volume").asLong(0));
        quote.put("isPositive", change >= 0);
        quote.put("timestamp", raw.path("datetime").asText(Instant.now().toString()));
        quote.put("provider", "twelvedata");
        return quote;
    }

    private Map<String, Object> fetchTwelveDataSingle(String symbol, String apiKey) {
        try {
            String tdSym = mapToTwelveDataSymbol(symbol);
            String url = "https://api.twelvedata.com/quote?symbol=" + encode(tdSym) + "&apikey=" + encode(apiKey);
            JsonNode raw = fetchJson(url, null);
            return formatTwelveDataQuote(raw, normalizeSymbol(symbol));
        } catch (Exception e) {
            return null;
        }
    }

    private Map<String, Object> fetchYahooChartQuote(String yahooSymbol) {
        try {
            String url = "https://query1.finance.yahoo.com/v8/finance/chart/" + encode(yahooSymbol) + "?interval=1d&range=1d";
            JsonNode json = fetchJson(url, null);
            JsonNode result = json.path("chart").path("result");
            if (!result.isArray() || result.isEmpty()) return null;

            JsonNode first = result.get(0);
            JsonNode meta = first.path("meta");
            if (meta.isMissingNode()) return null;

            double price = meta.hasNonNull("regularMarketPrice")
                    ? meta.path("regularMarketPrice").asDouble(0)
                    : meta.path("previousClose").asDouble(0);
            if (!Double.isFinite(price) || price <= 0) return null;

            double prevClose = meta.hasNonNull("chartPreviousClose")
                    ? meta.path("chartPreviousClose").asDouble(price)
                    : meta.path("previousClose").asDouble(price);
            double change = price - prevClose;
            double changePct = prevClose > 0 ? (change / prevClose) * 100.0 : 0.0;

            JsonNode ind = first.path("indicators").path("quote");
            JsonNode q0 = ind.isArray() && !ind.isEmpty() ? ind.get(0) : objectMapper.createObjectNode();

            double dayHigh = meta.hasNonNull("regularMarketDayHigh")
                    ? meta.path("regularMarketDayHigh").asDouble(price)
                    : maxFromArray(q0.path("high"), price);
            double dayLow = meta.hasNonNull("regularMarketDayLow")
                    ? meta.path("regularMarketDayLow").asDouble(price)
                    : minFromArray(q0.path("low"), price);
            long volume = meta.hasNonNull("regularMarketVolume")
                    ? meta.path("regularMarketVolume").asLong(0)
                    : lastLongFromArray(q0.path("volume"), 0L);

            String sym = meta.path("symbol").asText(yahooSymbol);
            String displaySym = sym.replaceAll("\\.(NS|BO)$", "");
            String exch = meta.path("fullExchangeName").asText(
                    meta.path("exchangeName").asText(yahooSymbol.endsWith(".NS") ? "NSE" : "GLOBAL")
            );
            String currency = meta.path("currency").asText(
                    (yahooSymbol.endsWith(".NS") || yahooSymbol.endsWith(".BO")) ? "INR" : "USD"
            );
            String name = meta.path("longName").asText(meta.path("shortName").asText(sym));
            long mTime = meta.path("regularMarketTime").asLong(0);
            String ts = mTime > 0 ? Instant.ofEpochSecond(mTime).toString() : Instant.now().toString();

            Map<String, Object> quote = new LinkedHashMap<>();
            quote.put("symbol", sym);
            quote.put("displaySymbol", displaySym);
            quote.put("name", name);
            quote.put("exchange", exch);
            quote.put("currency", currency);
            quote.put("price", round2(price));
            quote.put("previousClose", round2(prevClose));
            quote.put("change", round2(change));
            quote.put("changePercent", round2(changePct));
            quote.put("open", round2(meta.hasNonNull("regularMarketOpen") ? meta.path("regularMarketOpen").asDouble(prevClose) : prevClose));
            quote.put("high", round2(dayHigh));
            quote.put("low", round2(dayLow));
            quote.put("high52w", round2(meta.hasNonNull("fiftyTwoWeekHigh") ? meta.path("fiftyTwoWeekHigh").asDouble(dayHigh) : dayHigh));
            quote.put("low52w", round2(meta.hasNonNull("fiftyTwoWeekLow") ? meta.path("fiftyTwoWeekLow").asDouble(dayLow) : dayLow));
            quote.put("volume", volume);
            quote.put("isPositive", change >= 0);
            quote.put("timestamp", ts);
            quote.put("provider", "yahoo");
            return quote;
        } catch (Exception e) {
            return null;
        }
    }

    private double maxFromArray(JsonNode arr, double fallback) {
        if (arr == null || !arr.isArray()) return fallback;
        double max = Double.NEGATIVE_INFINITY;
        for (JsonNode n : arr) {
            if (n.isNumber()) max = Math.max(max, n.asDouble());
        }
        return max == Double.NEGATIVE_INFINITY ? fallback : max;
    }

    private double minFromArray(JsonNode arr, double fallback) {
        if (arr == null || !arr.isArray()) return fallback;
        double min = Double.POSITIVE_INFINITY;
        for (JsonNode n : arr) {
            if (n.isNumber()) min = Math.min(min, n.asDouble());
        }
        return min == Double.POSITIVE_INFINITY ? fallback : min;
    }

    private long lastLongFromArray(JsonNode arr, long fallback) {
        if (arr == null || !arr.isArray()) return fallback;
        long last = fallback;
        for (JsonNode n : arr) {
            if (n.isNumber()) last = n.asLong();
        }
        return last;
    }

    private Map<String, Object> fetchYahooNseQuote(String symbol) {
        String norm = normalizeSymbol(symbol);
        if (norm.isEmpty()) return null;
        if (norm.startsWith("^")) {
            return fetchYahooChartQuote(norm);
        }
        if (norm.endsWith(".NS") || norm.endsWith(".BO")) {
            Map<String, Object> direct = fetchYahooChartQuote(norm);
            if (direct != null) return direct;
            return fetchYahooChartQuote(norm.replaceAll("\\.(NS|BO)$", ""));
        }
        Map<String, Object> nse = fetchYahooChartQuote(norm + ".NS");
        if (nse != null) return nse;
        return fetchYahooChartQuote(norm);
    }

    public Map<String, Object> fetchSingleQuote(String rawSymbol, boolean bypassCache) {
        String symbol = normalizeSymbol(rawSymbol);
        if (symbol.isEmpty()) return null;

        long now = System.currentTimeMillis();
        if (!bypassCache) {
            CacheEntry<Map<String, Object>> cached = quoteCache.get(symbol);
            if (cached != null && cached.expiresAt() > now) {
                return cached.payload();
            }
        }

        CompletableFuture<Map<String, Object>> existing = inFlightRequests.get(symbol);
        if (existing != null) {
            try {
                return existing.get();
            } catch (Exception e) {
                return lastKnownQuotes.get(symbol);
            }
        }

        CompletableFuture<Map<String, Object>> future = CompletableFuture.supplyAsync(() -> {
            try {
                String apiKey = getTwelveDataApiKey();
                Map<String, Object> quote = null;
                if (!apiKey.isEmpty() && !symbol.startsWith("^")) {
                    quote = fetchTwelveDataSingle(symbol, apiKey);
                }
                if (quote == null) {
                    quote = fetchYahooNseQuote(symbol);
                }
                if (quote != null) {
                    if (!symbol.startsWith("^") && (!quote.containsKey("sector") || !quote.containsKey("logoUrl"))) {
                        StockProfileMeta profile = resolveProfileFromApi(symbol);
                        if (profile != null) {
                            if (profile.sector() != null && !profile.sector().isBlank() && !quote.containsKey("sector")) {
                                quote.put("sector", profile.sector());
                            }
                            if (profile.logoUrl() != null && !profile.logoUrl().isBlank() && !quote.containsKey("logoUrl")) {
                                quote.put("logoUrl", profile.logoUrl());
                            }
                        }
                    }
                    if (!quote.containsKey("market")) {
                        quote.put("market", (symbol.endsWith(".NS") || symbol.endsWith(".BO")) ? "IN" : "US");
                    }
                    quoteCache.put(symbol, new CacheEntry<>(quote, System.currentTimeMillis() + CACHE_TTL_MS));
                    lastKnownQuotes.put(symbol, quote);
                    return quote;
                }
                return lastKnownQuotes.get(symbol);
            } catch (Exception e) {
                return lastKnownQuotes.get(symbol);
            } finally {
                inFlightRequests.remove(symbol);
            }
        });

        inFlightRequests.put(symbol, future);
        try {
            return future.get();
        } catch (Exception e) {
            inFlightRequests.remove(symbol);
            return lastKnownQuotes.get(symbol);
        }
    }

    public List<Map<String, Object>> fetchBatchQuotes(List<String> symbols, boolean bypassCache) {
        List<String> unique = symbols.stream()
                .map(this::normalizeSymbol)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();

        List<CompletableFuture<Map<String, Object>>> futures = unique.stream()
                .map(sym -> CompletableFuture.supplyAsync(() -> fetchSingleQuote(sym, bypassCache)))
                .toList();

        return futures.stream()
                .map(CompletableFuture::join)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    public record TargetResolution(List<String> targetSymbols, int page, int limit, int total, int totalPages) {}

    public TargetResolution resolveTargetSymbols(String symbolsParam, Integer pageParam, Integer limitParam) {
        return resolveTargetSymbols(symbolsParam, "IN", pageParam, limitParam);
    }

    public TargetResolution resolveTargetSymbols(String symbolsParam, String marketParam, Integer pageParam, Integer limitParam) {
        if (symbolsParam != null && !symbolsParam.trim().isEmpty()) {
            List<String> list = Arrays.stream(symbolsParam.split(","))
                    .map(this::normalizeSymbol)
                    .filter(s -> !s.isEmpty())
                    .toList();
            return new TargetResolution(list, 1, Math.max(1, list.size()), list.size(), 1);
        }

        String market = marketParam == null ? "IN" : marketParam.trim().toUpperCase(Locale.ROOT);
        List<String> universe;
        if ("US".equals(market) || "USA".equals(market)) {
            universe = DEFAULT_US_STOCKS;
        } else if ("ALL".equals(market) || "GLOBAL".equals(market)) {
            universe = DEFAULT_ALL_STOCKS;
        } else {
            universe = DEFAULT_INDIAN_STOCKS;
        }

        int page = pageParam != null ? Math.max(1, pageParam) : 1;
        int limit = limitParam != null ? Math.min(50, Math.max(1, limitParam)) : 6;
        int total = universe.size();
        int totalPages = Math.max(1, (int) Math.ceil((double) total / limit));
        int safePage = Math.min(page, totalPages);
        int start = (safePage - 1) * limit;
        int end = Math.min(start + limit, total);
        return new TargetResolution(universe.subList(start, end), safePage, limit, total, totalPages);
    }

    public Map<String, Object> getIndianStocks(Integer page, Integer limit, String symbols, boolean refresh) {
        return getIndianStocks(page, limit, symbols, "IN", refresh);
    }

    public Map<String, Object> getIndianStocks(Integer page, Integer limit, String symbols, String market, boolean refresh) {
        return getIndianStocks(page, limit, symbols, market, null, refresh);
    }

    public Map<String, Object> getIndianStocks(Integer page, Integer limit, String symbols, String market, String query, boolean refresh) {
        String normMarket = market == null ? "IN" : market.trim().toUpperCase(Locale.ROOT);
        String trimmedQuery = query == null ? "" : query.trim();

        if (!trimmedQuery.isEmpty() && (symbols == null || symbols.trim().isEmpty())) {
            int maxResults = limit != null ? Math.min(25, Math.max(1, limit)) : 25;
            Map<String, Object> searchRes = searchStocks(trimmedQuery, normMarket, maxResults);
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> found = (List<Map<String, Object>>) searchRes.getOrDefault("data", List.of());
            List<String> matchedSymbols = found.stream()
                    .map(item -> String.valueOf(item.getOrDefault("symbol", "")))
                    .filter(s -> !s.isBlank())
                    .distinct()
                    .limit(maxResults)
                    .toList();
            List<Map<String, Object>> quotes = matchedSymbols.isEmpty()
                    ? List.of()
                    : fetchBatchQuotes(matchedSymbols, refresh);
            String provider = !getTwelveDataApiKey().isEmpty() ? "twelvedata" : "yahoo";

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("success", true);
            body.put("provider", provider);
            body.put("market", normMarket);
            body.put("query", trimmedQuery);
            body.put("page", 1);
            body.put("limit", maxResults);
            body.put("total", quotes.size());
            body.put("totalPages", 1);
            body.put("count", quotes.size());
            body.put("timestamp", Instant.now().toString());
            body.put("data", quotes);
            return body;
        }

        TargetResolution res = resolveTargetSymbols(symbols, normMarket, page, limit);
        List<Map<String, Object>> quotes = fetchBatchQuotes(res.targetSymbols(), refresh);
        String provider = !getTwelveDataApiKey().isEmpty() ? "twelvedata" : "yahoo";

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("provider", provider);
        body.put("market", normMarket);
        body.put("page", res.page());
        body.put("limit", res.limit());
        body.put("total", res.total());
        body.put("totalPages", res.totalPages());
        body.put("count", quotes.size());
        body.put("timestamp", Instant.now().toString());
        body.put("data", quotes);
        return body;
    }

    public Map<String, Object> searchStocks(String query) {
        return searchStocks(query, "ALL", 12);
    }

    public Map<String, Object> searchStocks(String query, String marketParam, int maxResults) {
        String q = query == null ? "" : query.trim();
        String apiKey = getTwelveDataApiKey();
        String provider = !apiKey.isEmpty() ? "twelvedata" : "yahoo";
        if (q.isEmpty()) {
            return Map.of("success", true, "provider", provider, "data", List.of());
        }

        String market = marketParam == null ? "ALL" : marketParam.trim().toUpperCase(Locale.ROOT);
        int limit = Math.max(1, Math.min(25, maxResults));

        try {
            if (!apiKey.isEmpty()) {
                String url = "https://api.twelvedata.com/symbol_search?symbol=" + encode(q) + "&outputsize=30&apikey=" + encode(apiKey);
                JsonNode json = fetchJson(url, null);
                JsonNode dataArr = json.path("data");
                List<Map<String, Object>> normalized = new ArrayList<>();
                if (dataArr.isArray()) {
                    for (int i = 0; i < dataArr.size() && normalized.size() < limit; i++) {
                        JsonNode item = dataArr.get(i);
                        String exch = item.path("exchange").asText("").toUpperCase(Locale.ROOT);
                        String suffix = "NSE".equals(exch) ? ".NS" : ("BSE".equals(exch) ? ".BO" : "");
                        boolean isIndian = !suffix.isEmpty() || "INDIA".equalsIgnoreCase(item.path("country").asText(""));
                        if ("IN".equals(market) && !isIndian) continue;
                        if (("US".equals(market) || "USA".equals(market)) && (isIndian || !"UNITED STATES".equalsIgnoreCase(item.path("country").asText("")))) continue;

                        String baseSym = item.path("symbol").asText("").toUpperCase(Locale.ROOT);
                        String fullSym = (!suffix.isEmpty() && !baseSym.endsWith(suffix)) ? baseSym + suffix : baseSym;

                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("symbol", fullSym);
                        row.put("displaySymbol", baseSym);
                        row.put("name", item.path("instrument_name").asText(baseSym));
                        row.put("exchange", item.path("exchange").asText("NSE"));
                        row.put("country", item.path("country").asText(isIndian ? "India" : "United States"));
                        row.put("currency", item.path("currency").asText(isIndian ? "INR" : "USD"));
                        row.put("type", item.path("instrument_type").asText("Common Stock"));
                        normalized.add(row);
                    }
                }
                return Map.of("success", true, "provider", "twelvedata", "data", normalized);
            }

            String url = "https://query1.finance.yahoo.com/v1/finance/search?q=" + encode(q) + "&quotesCount=25&newsCount=0";
            JsonNode json = fetchJson(url, null);
            JsonNode quotesArr = json.path("quotes");
            List<Map<String, Object>> normalized = new ArrayList<>();
            if (quotesArr.isArray()) {
                for (JsonNode item : quotesArr) {
                    if (normalized.size() >= limit) break;
                    String sym = item.path("symbol").asText("").toUpperCase(Locale.ROOT);
                    String qType = item.path("quoteType").asText("");
                    if (sym.isEmpty() || (!qType.isEmpty() && !"EQUITY".equalsIgnoreCase(qType) && !"ETF".equalsIgnoreCase(qType))) {
                        continue;
                    }
                    boolean isIndian = sym.endsWith(".NS") || sym.endsWith(".BO");
                    String exchCode = item.path("exchange").asText("").toUpperCase(Locale.ROOT);
                    boolean isUs = !sym.contains(".") || Set.of("NMS", "NYQ", "NGM", "ASE", "NCM", "PCX", "BTS", "NAS", "NYSE").contains(exchCode);
                    if ("IN".equals(market) && !isIndian) continue;
                    if (("US".equals(market) || "USA".equals(market)) && (isIndian || !isUs)) continue;

                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("symbol", sym);
                    row.put("displaySymbol", sym.replaceAll("\\.(NS|BO)$", ""));
                    row.put("name", item.path("longname").asText(item.path("shortname").asText(sym)));
                    row.put("exchange", item.path("exchDisp").asText(item.path("exchange").asText("NSE")));
                    row.put("country", isIndian ? "India" : (isUs ? "United States" : "Global"));
                    row.put("currency", isIndian ? "INR" : "USD");
                    row.put("type", qType.isEmpty() ? "EQUITY" : qType);
                    normalized.add(row);
                }
            }
            return Map.of("success", true, "provider", "yahoo", "data", normalized);
        } catch (Exception e) {
            return Map.of("success", false, "message", e.getMessage(), "data", List.of());
        }
    }

    public Map<String, Object> getStockHistory(String rawSymbol, String rangeParam) {
        String rawSym = normalizeSymbol(rawSymbol == null || rawSymbol.isBlank() ? "RELIANCE.NS" : rawSymbol);
        String range = (rangeParam == null || rangeParam.isBlank() ? "1M" : rangeParam).toUpperCase(Locale.ROOT);
        String cacheKey = rawSym + ":" + range;
        CacheEntry<Map<String, Object>> cached = historyCache.get(cacheKey);
        if (cached != null && cached.expiresAt() > System.currentTimeMillis()) {
            return cached.payload();
        }

        record RangeCfg(String yahooRange, String interval, String tdInterval, int tdOutput) {}
        Map<String, RangeCfg> rangeMap = Map.of(
                "1D", new RangeCfg("1d", "5m", "5min", 78),
                "1W", new RangeCfg("5d", "30m", "30min", 65),
                "1M", new RangeCfg("1mo", "1d", "1day", 30),
                "1Y", new RangeCfg("1y", "1wk", "1week", 52),
                "5Y", new RangeCfg("5y", "1mo", "1month", 60),
                "ALL", new RangeCfg("max", "1mo", "1month", 300)
        );
        RangeCfg cfg = rangeMap.getOrDefault(range, rangeMap.get("1M"));
        long ttl = "1D".equals(range) ? 15_000L : 60_000L;

        try {
            String apiKey = getTwelveDataApiKey();
            if (!apiKey.isEmpty() && !rawSym.startsWith("^")) {
                try {
                    String tdSym = mapToTwelveDataSymbol(rawSym);
                    String url = "https://api.twelvedata.com/time_series?symbol=" + encode(tdSym)
                            + "&interval=" + cfg.tdInterval() + "&outputsize=" + cfg.tdOutput() + "&apikey=" + encode(apiKey);
                    JsonNode json = fetchJson(url, null);
                    JsonNode values = json.path("values");
                    if (values.isArray() && !values.isEmpty()) {
                        List<Map<String, Object>> points = new ArrayList<>();
                        for (int i = values.size() - 1; i >= 0; i--) {
                            JsonNode v = values.get(i);
                            double p = v.path("close").asDouble(0);
                            if (p > 0) {
                                points.add(Map.of(
                                        "timestamp", v.path("datetime").asText(""),
                                        "price", p,
                                        "volume", v.path("volume").asLong(0)
                                ));
                            }
                        }
                        if (!points.isEmpty()) {
                            Map<String, Object> payload = Map.of(
                                    "success", true,
                                    "symbol", rawSym,
                                    "range", range,
                                    "source", "TWELVEDATA",
                                    "dataStatus", "LIVE",
                                    "points", points
                            );
                            historyCache.put(cacheKey, new CacheEntry<>(payload, System.currentTimeMillis() + ttl));
                            return payload;
                        }
                    }
                } catch (Exception ignored) {}
            }

            List<String> candidates = (rawSym.startsWith("^") || rawSym.endsWith(".NS") || rawSym.endsWith(".BO"))
                    ? List.of(rawSym)
                    : List.of(rawSym + ".NS", rawSym);

            for (String sym : candidates) {
                try {
                    String url = "https://query1.finance.yahoo.com/v8/finance/chart/" + encode(sym)
                            + "?interval=" + cfg.interval() + "&range=" + cfg.yahooRange();
                    JsonNode json = fetchJson(url, null);
                    JsonNode resultArr = json.path("chart").path("result");
                    if (!resultArr.isArray() || resultArr.isEmpty()) continue;

                    JsonNode res0 = resultArr.get(0);
                    JsonNode tsArr = res0.path("timestamp");
                    if (!tsArr.isArray()) continue;
                    JsonNode q0 = res0.path("indicators").path("quote").get(0);
                    JsonNode closes = q0.path("close");
                    JsonNode volumes = q0.path("volume");

                    List<Map<String, Object>> points = new ArrayList<>();
                    for (int i = 0; i < tsArr.size(); i++) {
                        JsonNode cNode = closes.get(i);
                        if (cNode == null || !cNode.isNumber()) continue;
                        double p = cNode.asDouble();
                        if (p <= 0) continue;
                        long ts = tsArr.get(i).asLong();
                        long vol = (volumes != null && volumes.get(i) != null && volumes.get(i).isNumber())
                                ? volumes.get(i).asLong() : 0L;
                        points.add(Map.of(
                                "timestamp", Instant.ofEpochSecond(ts).toString(),
                                "price", p,
                                "volume", vol
                        ));
                    }
                    if (!points.isEmpty()) {
                        Map<String, Object> payload = Map.of(
                                "success", true,
                                "symbol", sym,
                                "range", range,
                                "source", "YAHOO_FINANCE",
                                "dataStatus", "LIVE",
                                "points", points
                        );
                        historyCache.put(cacheKey, new CacheEntry<>(payload, System.currentTimeMillis() + ttl));
                        return payload;
                    }
                } catch (Exception ignored) {}
            }

            return Map.of("success", true, "symbol", rawSym, "range", range, "source", "NONE", "dataStatus", "EMPTY", "points", List.of());
        } catch (Exception e) {
            return Map.of("success", false, "message", e.getMessage(), "points", List.of());
        }
    }

    private YahooAuth getYahooAuth(boolean force) throws Exception {
        YahooAuth current = yahooAuthCache;
        if (!force && !current.crumb().isEmpty() && current.expiresAt() > System.currentTimeMillis()) {
            return current;
        }
        synchronized (yahooAuthLock) {
            current = yahooAuthCache;
            if (!force && !current.crumb().isEmpty() && current.expiresAt() > System.currentTimeMillis()) {
                return current;
            }
            HttpRequest r1Req = HttpRequest.newBuilder()
                    .uri(URI.create("https://fc.yahoo.com"))
                    .timeout(Duration.ofSeconds(6))
                    .header("User-Agent", USER_AGENT)
                    .GET()
                    .build();
            HttpResponse<String> r1 = httpClient.send(r1Req, HttpResponse.BodyHandlers.ofString());
            List<String> cookies = r1.headers().allValues("set-cookie");
            String cookieHeader = cookies.stream()
                    .map(c -> c.split(";")[0])
                    .collect(Collectors.joining("; "));

            HttpRequest r2Req = HttpRequest.newBuilder()
                    .uri(URI.create("https://query1.finance.yahoo.com/v1/test/getcrumb"))
                    .timeout(Duration.ofSeconds(6))
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "text/plain,*/*")
                    .header("Cookie", cookieHeader)
                    .GET()
                    .build();
            HttpResponse<String> r2 = httpClient.send(r2Req, HttpResponse.BodyHandlers.ofString());
            String crumb = r2.body() != null ? r2.body().trim() : "";
            if (r2.statusCode() < 200 || r2.statusCode() >= 300 || crumb.isEmpty() || crumb.contains("<") || crumb.contains("{")) {
                throw new RuntimeException("Failed to obtain Yahoo Finance crumb");
            }
            yahooAuthCache = new YahooAuth(cookieHeader, crumb, System.currentTimeMillis() + 30 * 60_000L);
            return yahooAuthCache;
        }
    }

    private JsonNode fetchYahooQuoteSummary(String rawSym) {
        if (rawSym.startsWith("^")) return null;
        List<String> candidates = (rawSym.endsWith(".NS") || rawSym.endsWith(".BO"))
                ? List.of(rawSym)
                : List.of(rawSym + ".NS", rawSym);
        String modules = "price,assetProfile,summaryDetail,defaultKeyStatistics,financialData,incomeStatementHistory,incomeStatementHistoryQuarterly";

        for (String sym : candidates) {
            try {
                YahooAuth auth = getYahooAuth(false);
                String url = "https://query2.finance.yahoo.com/v10/finance/quoteSummary/" + encode(sym)
                        + "?modules=" + modules + "&crumb=" + encode(auth.crumb());
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(6))
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "application/json")
                        .header("Cookie", auth.cookie())
                        .GET()
                        .build();
                HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() == 401 || res.statusCode() == 403) {
                    auth = getYahooAuth(true);
                    String retryUrl = "https://query2.finance.yahoo.com/v10/finance/quoteSummary/" + encode(sym)
                            + "?modules=" + modules + "&crumb=" + encode(auth.crumb());
                    HttpRequest retryReq = HttpRequest.newBuilder()
                            .uri(URI.create(retryUrl))
                            .timeout(Duration.ofSeconds(6))
                            .header("User-Agent", USER_AGENT)
                            .header("Accept", "application/json")
                            .header("Cookie", auth.cookie())
                            .GET()
                            .build();
                    res = httpClient.send(retryReq, HttpResponse.BodyHandlers.ofString());
                }
                if (res.statusCode() < 200 || res.statusCode() >= 300) continue;
                JsonNode json = objectMapper.readTree(res.body());
                JsonNode arr = json.path("quoteSummary").path("result");
                if (arr.isArray() && !arr.isEmpty()) {
                    return arr.get(0);
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private StockProfileMeta resolveProfileFromApi(String rawSym) {
        String key = normalizeSymbol(rawSym);
        if (key.isEmpty() || key.startsWith("^")) return null;
        StockProfileMeta cached = profileCache.get(key);
        if (cached != null) return cached;

        List<String> candidates = (key.endsWith(".NS") || key.endsWith(".BO"))
                ? List.of(key)
                : List.of(key + ".NS", key);

        for (String sym : candidates) {
            try {
                YahooAuth auth = getYahooAuth(false);
                String url = "https://query2.finance.yahoo.com/v10/finance/quoteSummary/" + encode(sym)
                        + "?modules=assetProfile&crumb=" + encode(auth.crumb());
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(4))
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "application/json")
                        .header("Cookie", auth.cookie())
                        .GET()
                        .build();
                HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() == 401 || res.statusCode() == 403) {
                    auth = getYahooAuth(true);
                    url = "https://query2.finance.yahoo.com/v10/finance/quoteSummary/" + encode(sym)
                            + "?modules=assetProfile&crumb=" + encode(auth.crumb());
                    req = HttpRequest.newBuilder()
                            .uri(URI.create(url))
                            .timeout(Duration.ofSeconds(4))
                            .header("User-Agent", USER_AGENT)
                            .header("Accept", "application/json")
                            .header("Cookie", auth.cookie())
                            .GET()
                            .build();
                    res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
                }
                if (res.statusCode() < 200 || res.statusCode() >= 300) continue;
                JsonNode json = objectMapper.readTree(res.body());
                JsonNode arr = json.path("quoteSummary").path("result");
                if (arr.isArray() && !arr.isEmpty()) {
                    JsonNode profile = arr.get(0).path("assetProfile");
                    String sector = profile.path("sector").asText("").trim();
                    if (sector.isEmpty()) {
                        sector = profile.path("industry").asText("").trim();
                    }
                    String website = profile.path("website").asText("").trim();
                    String logoUrl = buildLogoUrlFromWebsite(website);
                    if (!sector.isEmpty() || logoUrl != null) {
                        StockProfileMeta meta = new StockProfileMeta(sector, logoUrl);
                        profileCache.put(key, meta);
                        return meta;
                    }
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private String buildLogoUrlFromWebsite(String website) {
        if (website == null || website.isBlank()) return null;
        try {
            String normalized = website.startsWith("http") ? website : "https://" + website;
            String host = URI.create(normalized).getHost();
            if (host == null || host.isBlank()) return null;
            if (host.startsWith("www.")) {
                host = host.substring(4);
            }
            return "https://www.google.com/s2/favicons?domain=" + encode(host) + "&sz=128";
        } catch (Exception e) {
            return null;
        }
    }

    private CandleResult fetchOhlcvCandles(String rawSym, String apiKey) {
        if (!apiKey.isEmpty() && !rawSym.startsWith("^")) {
            try {
                String tdSym = mapToTwelveDataSymbol(rawSym);
                String url = "https://api.twelvedata.com/time_series?symbol=" + encode(tdSym)
                        + "&interval=1day&outputsize=90&apikey=" + encode(apiKey);
                JsonNode json = fetchJson(url, null);
                JsonNode values = json.path("values");
                if (values.isArray() && !values.isEmpty()) {
                    List<Candle> candles = new ArrayList<>();
                    for (int i = values.size() - 1; i >= 0; i--) {
                        JsonNode v = values.get(i);
                        double close = v.path("close").asDouble(0);
                        if (close > 0) {
                            candles.add(new Candle(
                                    v.path("datetime").asText(""),
                                    v.path("open").asDouble(close),
                                    v.path("high").asDouble(close),
                                    v.path("low").asDouble(close),
                                    close,
                                    v.path("volume").asLong(0)
                            ));
                        }
                    }
                    if (!candles.isEmpty()) return new CandleResult("twelvedata", candles);
                }
            } catch (Exception ignored) {}
        }

        List<String> candidates = (rawSym.startsWith("^") || rawSym.endsWith(".NS") || rawSym.endsWith(".BO"))
                ? List.of(rawSym)
                : List.of(rawSym + ".NS", rawSym);

        for (String sym : candidates) {
            try {
                String url = "https://query1.finance.yahoo.com/v8/finance/chart/" + encode(sym) + "?interval=1d&range=6mo";
                JsonNode json = fetchJson(url, null);
                JsonNode arr = json.path("chart").path("result");
                if (!arr.isArray() || arr.isEmpty()) continue;
                JsonNode res0 = arr.get(0);
                JsonNode tsArr = res0.path("timestamp");
                if (!tsArr.isArray()) continue;
                JsonNode q0 = res0.path("indicators").path("quote").get(0);
                JsonNode opens = q0.path("open");
                JsonNode highs = q0.path("high");
                JsonNode lows = q0.path("low");
                JsonNode closes = q0.path("close");
                JsonNode vols = q0.path("volume");

                List<Candle> candles = new ArrayList<>();
                for (int i = 0; i < tsArr.size(); i++) {
                    JsonNode cNode = closes.get(i);
                    if (cNode == null || !cNode.isNumber()) continue;
                    double close = cNode.asDouble();
                    if (close <= 0) continue;
                    double open = (opens != null && opens.get(i) != null && opens.get(i).isNumber()) ? opens.get(i).asDouble() : close;
                    double high = (highs != null && highs.get(i) != null && highs.get(i).isNumber()) ? highs.get(i).asDouble() : close;
                    double low = (lows != null && lows.get(i) != null && lows.get(i).isNumber()) ? lows.get(i).asDouble() : close;
                    long vol = (vols != null && vols.get(i) != null && vols.get(i).isNumber()) ? vols.get(i).asLong() : 0L;
                    candles.add(new Candle(Instant.ofEpochSecond(tsArr.get(i).asLong()).toString(), open, high, low, close, vol));
                }
                if (!candles.isEmpty()) return new CandleResult("yahoo", candles);
            } catch (Exception ignored) {}
        }
        return new CandleResult("none", List.of());
    }

    private Double calcSMA(List<Double> values, int period) {
        if (values.size() < period) return null;
        double sum = 0;
        for (int i = values.size() - period; i < values.size(); i++) sum += values.get(i);
        return round2(sum / period);
    }

    private Double calcEMA(List<Double> values, int period) {
        if (values.size() < period) return null;
        double k = 2.0 / (period + 1);
        double ema = 0;
        for (int i = 0; i < period; i++) ema += values.get(i);
        ema /= period;
        for (int i = period; i < values.size(); i++) {
            ema = values.get(i) * k + ema * (1.0 - k);
        }
        return round2(ema);
    }

    private Double calcRSI(List<Double> closes, int period) {
        if (closes.size() <= period) return null;
        double gains = 0, losses = 0;
        for (int i = 1; i <= period; i++) {
            double diff = closes.get(i) - closes.get(i - 1);
            if (diff >= 0) gains += diff;
            else losses += Math.abs(diff);
        }
        double avgGain = gains / period;
        double avgLoss = losses / period;
        for (int i = period + 1; i < closes.size(); i++) {
            double diff = closes.get(i) - closes.get(i - 1);
            double g = diff >= 0 ? diff : 0;
            double l = diff < 0 ? Math.abs(diff) : 0;
            avgGain = (avgGain * (period - 1) + g) / period;
            avgLoss = (avgLoss * (period - 1) + l) / period;
        }
        if (avgLoss == 0) return 100.0;
        double rs = avgGain / avgLoss;
        return round2(100.0 - 100.0 / (1.0 + rs));
    }

    private Double calcATR(List<Candle> candles, int period) {
        if (candles.size() <= period) return null;
        List<Double> trs = new ArrayList<>();
        for (int i = 1; i < candles.size(); i++) {
            Candle cur = candles.get(i);
            double prevClose = candles.get(i - 1).close();
            double tr = Math.max(cur.high() - cur.low(),
                    Math.max(Math.abs(cur.high() - prevClose), Math.abs(cur.low() - prevClose)));
            trs.add(tr);
        }
        if (trs.size() < period) return null;
        double sum = 0;
        for (int i = trs.size() - period; i < trs.size(); i++) sum += trs.get(i);
        return round2(sum / period);
    }

    public Map<String, Object> getStockDetails(String rawSymbol, boolean bypassCache) {
        String rawSym = normalizeSymbol(rawSymbol == null || rawSymbol.isBlank() ? "RELIANCE.NS" : rawSymbol);
        CacheEntry<Map<String, Object>> cached = detailsCache.get(rawSym);
        if (!bypassCache && cached != null && cached.expiresAt() > System.currentTimeMillis()) {
            return cached.payload();
        }

        String apiKey = getTwelveDataApiKey();
        Map<String, Object> quote = fetchSingleQuote(rawSym, bypassCache);
        double livePrice = quote != null ? ((Number) quote.get("price")).doubleValue() : 0.0;
        String companyName = quote != null ? String.valueOf(quote.get("name")) : rawSym.replaceAll("\\.(NS|BO)$", "");
        String tdSymbol = mapToTwelveDataSymbol(rawSym);

        CompletableFuture<CandleResult> candleFuture = CompletableFuture.supplyAsync(() -> fetchOhlcvCandles(rawSym, apiKey));
        CompletableFuture<JsonNode> newsFuture = CompletableFuture.supplyAsync(() -> {
            try {
                return fetchJson("https://query1.finance.yahoo.com/v1/finance/search?q=" + encode(companyName) + "&quotesCount=1&newsCount=6", null);
            } catch (Exception e) {
                return null;
            }
        });
        CompletableFuture<JsonNode> tdStatsFuture = (!apiKey.isEmpty() && !rawSym.startsWith("^"))
                ? CompletableFuture.supplyAsync(() -> {
                    try {
                        return fetchJson("https://api.twelvedata.com/statistics?symbol=" + encode(tdSymbol) + "&apikey=" + encode(apiKey), null);
                    } catch (Exception e) {
                        return null;
                    }
                })
                : CompletableFuture.completedFuture(null);
        CompletableFuture<JsonNode> tdIncomeQFuture = (!apiKey.isEmpty() && !rawSym.startsWith("^"))
                ? CompletableFuture.supplyAsync(() -> {
                    try {
                        return fetchJson("https://api.twelvedata.com/income_statement?symbol=" + encode(tdSymbol) + "&period=quarterly&apikey=" + encode(apiKey), null);
                    } catch (Exception e) {
                        return null;
                    }
                })
                : CompletableFuture.completedFuture(null);
        CompletableFuture<JsonNode> tdIncomeAFuture = (!apiKey.isEmpty() && !rawSym.startsWith("^"))
                ? CompletableFuture.supplyAsync(() -> {
                    try {
                        return fetchJson("https://api.twelvedata.com/income_statement?symbol=" + encode(tdSymbol) + "&period=annual&apikey=" + encode(apiKey), null);
                    } catch (Exception e) {
                        return null;
                    }
                })
                : CompletableFuture.completedFuture(null);
        CompletableFuture<JsonNode> ySummaryFuture = CompletableFuture.supplyAsync(() -> fetchYahooQuoteSummary(rawSym));

        CandleResult candleRes = candleFuture.join();
        JsonNode newsRes = newsFuture.join();
        JsonNode tdStats = tdStatsFuture.join();
        JsonNode tdIncomeQ = tdIncomeQFuture.join();
        JsonNode tdIncomeA = tdIncomeAFuture.join();
        JsonNode ySummary = ySummaryFuture.join();

        // Technicals & Order Strength
        Map<String, Object> technicals = null;
        Map<String, Object> orderStrength = null;
        List<Candle> candles = candleRes.candles();
        if (!candles.isEmpty()) {
            List<Double> closes = candles.stream().map(Candle::close).toList();
            Double rsi14 = calcRSI(closes, 14);
            Double sma20 = calcSMA(closes, 20);
            Double sma50 = calcSMA(closes, 50);
            Double ema20 = calcEMA(closes, 20);
            Double ema12 = calcEMA(closes, 12);
            Double ema26 = calcEMA(closes, 26);
            Double macd = (ema12 != null && ema26 != null) ? round2(ema12 - ema26) : null;
            Double atr14 = calcATR(candles, 14);

            int avgStart = Math.max(0, candles.size() - 20);
            long avgVol = Math.round(candles.subList(avgStart, candles.size()).stream().mapToLong(Candle::volume).average().orElse(0));

            Candle ref = candles.size() >= 2 ? candles.get(candles.size() - 2) : candles.get(candles.size() - 1);
            double pivot = round2((ref.high() + ref.low() + ref.close()) / 3.0);
            double r1 = round2(2.0 * pivot - ref.low());
            double s1 = round2(2.0 * pivot - ref.high());

            int strStart = Math.max(0, candles.size() - 14);
            double buyPressure = 0, sellPressure = 0;
            for (Candle c : candles.subList(strStart, candles.size())) {
                double vol = c.volume() > 0 ? c.volume() : 1.0;
                double rng = c.high() - c.low();
                double clv = rng > 0 ? Math.min(1.0, Math.max(0.0, (c.close() - c.low()) / rng)) : (c.close() >= c.open() ? 0.65 : 0.35);
                buyPressure += vol * clv;
                sellPressure += vol * (1.0 - clv);
            }
            double totalP = (buyPressure + sellPressure) > 0 ? (buyPressure + sellPressure) : 1.0;
            double buyerPct = Math.round((buyPressure / totalP) * 1000.0) / 10.0;
            double sellerPct = Math.round((100.0 - buyerPct) * 10.0) / 10.0;

            String rsiSignal = "Neutral";
            if (rsi14 != null) {
                if (rsi14 >= 70) rsiSignal = "Overbought";
                else if (rsi14 <= 30) rsiSignal = "Oversold";
                else if (rsi14 >= 55) rsiSignal = "Bullish Momentum";
                else if (rsi14 <= 45) rsiSignal = "Bearish Momentum";
            }

            String trendSignal = "Neutral";
            if (sma20 != null && sma50 != null) {
                if (livePrice > sma20 && sma20 > sma50) trendSignal = "Strong Bullish";
                else if (livePrice > sma20) trendSignal = "Bullish";
                else if (livePrice < sma20 && sma20 < sma50) trendSignal = "Strong Bearish";
                else if (livePrice < sma20) trendSignal = "Bearish";
            }

            String sentiment = "Balanced";
            if (buyerPct >= 62) sentiment = "Strong Buyers";
            else if (buyerPct >= 53) sentiment = "Buyers Dominant";
            else if (sellerPct >= 62) sentiment = "Strong Sellers";
            else if (sellerPct >= 53) sentiment = "Sellers Dominant";

            technicals = new LinkedHashMap<>();
            technicals.put("rsi14", rsi14);
            technicals.put("rsiSignal", rsiSignal);
            technicals.put("sma20", sma20);
            technicals.put("sma50", sma50);
            technicals.put("ema20", ema20);
            technicals.put("macd", macd);
            technicals.put("atr14", atr14);
            technicals.put("avgVolume", avgVol);
            technicals.put("pivot", pivot);
            technicals.put("resistanceR1", r1);
            technicals.put("supportS1", s1);
            technicals.put("trendSignal", trendSignal);

            orderStrength = new LinkedHashMap<>();
            orderStrength.put("buyerStrengthPct", buyerPct);
            orderStrength.put("sellerStrengthPct", sellerPct);
            orderStrength.put("buyVolume", Math.round(buyPressure));
            orderStrength.put("sellVolume", Math.round(sellPressure));
            orderStrength.put("sentiment", sentiment);
        }

        // Fundamentals
        Map<String, Object> fundamentals = null;
        if (tdStats != null && tdStats.hasNonNull("statistics")) {
            JsonNode sr = tdStats.path("statistics");
            JsonNode vm = sr.path("valuations_metrics");
            JsonNode fs = sr.path("financials");
            JsonNode ss = sr.path("stock_statistics");
            JsonNode ds = sr.path("dividends_and_splits");
            fundamentals = new LinkedHashMap<>();
            fundamentals.put("available", true);
            fundamentals.put("provider", "twelvedata");
            fundamentals.put("marketCap", vm.path("market_capitalization").asDouble(0) > 0 ? vm.path("market_capitalization").asDouble() : null);
            fundamentals.put("peRatio", vm.path("trailing_pe").asDouble(0) > 0 ? vm.path("trailing_pe").asDouble() : null);
            fundamentals.put("priceToBook", vm.path("price_to_book_mrq").asDouble(0) > 0 ? vm.path("price_to_book_mrq").asDouble() : null);
            fundamentals.put("eps", fs.path("income_statement").path("diluted_eps_ttm").asDouble(fs.path("diluted_eps_ttm").asDouble(0)));
            fundamentals.put("profitMargin", fs.path("profit_margin").asDouble(0));
            fundamentals.put("operatingMargin", fs.path("operating_margin").asDouble(0));
            fundamentals.put("roe", fs.path("return_on_equity_ttm").asDouble(0));
            fundamentals.put("revenueTtm", fs.path("income_statement").path("revenue_ttm").asDouble(fs.path("revenue_ttm").asDouble(0)));
            fundamentals.put("ebitda", fs.path("income_statement").path("ebitda").asDouble(fs.path("ebitda").asDouble(0)));
            fundamentals.put("netIncomeTtm", fs.path("income_statement").path("net_income_to_common_ttm").asDouble(fs.path("net_income_to_common_ttm").asDouble(0)));
            fundamentals.put("beta", ss.path("beta").asDouble(0));
            fundamentals.put("dividendYield", ds.path("trailing_annual_dividend_yield").asDouble(ds.path("forward_annual_dividend_yield").asDouble(0)));
        }

        List<Map<String, Object>> profitStatement = parseTwelveDataIncome(tdIncomeQ, 8);
        List<Map<String, Object>> annualStatement = parseTwelveDataIncome(tdIncomeA, 5);

        if (ySummary != null) {
            if (fundamentals == null) {
                JsonNode yp = ySummary.path("price");
                JsonNode ysd = ySummary.path("summaryDetail");
                JsonNode yks = ySummary.path("defaultKeyStatistics");
                JsonNode yfd = ySummary.path("financialData");
                fundamentals = new LinkedHashMap<>();
                fundamentals.put("available", true);
                fundamentals.put("provider", "yahoo");
                double mcap = yp.path("marketCap").path("raw").asDouble(ysd.path("marketCap").path("raw").asDouble(0));
                fundamentals.put("marketCap", mcap > 0 ? mcap : null);
                double pe = ysd.path("trailingPE").path("raw").asDouble(0);
                fundamentals.put("peRatio", pe > 0 ? pe : null);
                double pb = yks.path("priceToBook").path("raw").asDouble(0);
                fundamentals.put("priceToBook", pb > 0 ? pb : null);
                double eps = yks.path("trailingEps").path("raw").asDouble(0);
                fundamentals.put("eps", eps != 0 ? eps : null);
                fundamentals.put("profitMargin", yfd.path("profitMargins").path("raw").asDouble(0));
                fundamentals.put("operatingMargin", yfd.path("operatingMargins").path("raw").asDouble(0));
                fundamentals.put("roe", yfd.path("returnOnEquity").path("raw").asDouble(0));
                double revTtm = yfd.path("totalRevenue").path("raw").asDouble(0);
                fundamentals.put("revenueTtm", revTtm > 0 ? revTtm : null);
                double ebitda = yfd.path("ebitda").path("raw").asDouble(0);
                fundamentals.put("ebitda", ebitda != 0 ? ebitda : null);
                double netTtm = yks.path("netIncomeToCommon").path("raw").asDouble(0);
                fundamentals.put("netIncomeTtm", netTtm != 0 ? netTtm : null);
                double beta = yks.path("beta").path("raw").asDouble(ysd.path("beta").path("raw").asDouble(0));
                fundamentals.put("beta", beta != 0 ? beta : null);
                fundamentals.put("dividendYield", ysd.path("dividendYield").path("raw").asDouble(ysd.path("trailingAnnualDividendYield").path("raw").asDouble(0)));
            }
            double sharesOut = ySummary.path("defaultKeyStatistics").path("sharesOutstanding").path("raw").asDouble(0);
            if (profitStatement.isEmpty()) {
                profitStatement = parseYahooIncome(ySummary.path("incomeStatementHistoryQuarterly").path("incomeStatementHistory"), 8, sharesOut);
            }
            if (annualStatement.isEmpty()) {
                annualStatement = parseYahooIncome(ySummary.path("incomeStatementHistory").path("incomeStatementHistory"), 5, sharesOut);
            }
        }

        if (fundamentals == null) {
            fundamentals = new LinkedHashMap<>();
            fundamentals.put("available", false);
            fundamentals.put("provider", !apiKey.isEmpty() ? "twelvedata_unavailable" : "yahoo_unavailable");
            fundamentals.put("marketCap", null);
            fundamentals.put("peRatio", null);
            fundamentals.put("eps", null);
        }

        // Exact Bid & Ask from API (null when exchange is closed / 0)
        double rawBid = ySummary != null ? ySummary.path("summaryDetail").path("bid").path("raw").asDouble(0) : 0;
        double rawAsk = ySummary != null ? ySummary.path("summaryDetail").path("ask").path("raw").asDouble(0) : 0;
        Double bidPrice = rawBid > 0 ? round2(rawBid) : null;
        Double askPrice = rawAsk > 0 ? round2(rawAsk) : null;
        Double spread = (bidPrice != null && askPrice != null) ? round2(askPrice - bidPrice) : null;
        Double spreadPercent = (spread != null && livePrice > 0) ? round3((spread / livePrice) * 100.0) : null;

        Map<String, Object> orderBook = new LinkedHashMap<>();
        orderBook.put("bidPrice", bidPrice);
        orderBook.put("askPrice", askPrice);
        orderBook.put("spread", spread);
        orderBook.put("spreadPercent", spreadPercent);

        List<Map<String, Object>> news = new ArrayList<>();
        if (newsRes != null && newsRes.path("news").isArray()) {
            for (JsonNode n : newsRes.path("news")) {
                if (news.size() >= 6) break;
                long pubTime = n.path("providerPublishTime").asLong(0);
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("uuid", n.path("uuid").asText(n.path("link").asText()));
                item.put("title", n.path("title").asText(""));
                item.put("publisher", n.path("publisher").asText("Market Wire"));
                item.put("link", n.path("link").asText(""));
                item.put("publishedAt", pubTime > 0 ? Instant.ofEpochSecond(pubTime).toString() : null);
                news.add(item);
            }
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("success", true);
        payload.put("symbol", quote != null ? quote.get("symbol") : rawSym);
        payload.put("provider", !apiKey.isEmpty() ? "twelvedata" : "yahoo");
        payload.put("hasTwelveDataKey", !apiKey.isEmpty());
        payload.put("quote", quote);
        payload.put("orderBook", orderBook);
        payload.put("technicals", technicals);
        payload.put("orderStrength", orderStrength);
        payload.put("fundamentals", fundamentals);
        payload.put("profitStatement", profitStatement);
        payload.put("annualStatement", annualStatement);
        payload.put("news", news);
        payload.put("timestamp", Instant.now().toString());

        detailsCache.put(rawSym, new CacheEntry<>(payload, System.currentTimeMillis() + 30_000L));
        return payload;
    }

    private List<Map<String, Object>> parseTwelveDataIncome(JsonNode root, int maxRows) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (root == null || !root.path("income_statement").isArray()) return rows;
        JsonNode arr = root.path("income_statement");
        for (int i = 0; i < Math.min(maxRows, arr.size()); i++) {
            JsonNode r = arr.get(i);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("fiscalDate", r.path("fiscal_date").asText(r.path("date").asText("")));
            row.put("revenue", r.path("sales").asDouble(0));
            row.put("grossProfit", r.path("gross_profit").asDouble(0));
            row.put("operatingIncome", r.path("operating_income").asDouble(0));
            row.put("netIncome", r.path("net_income").asDouble(0));
            row.put("ebitda", r.path("ebitda").asDouble(0));
            row.put("eps", r.hasNonNull("eps_diluted") ? r.path("eps_diluted").asDouble(0) : r.path("eps").asDouble(0));
            rows.add(row);
        }
        return rows;
    }

    private List<Map<String, Object>> parseYahooIncome(JsonNode arr, int maxRows, double sharesOut) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (arr == null || !arr.isArray()) return rows;
        for (int i = 0; i < Math.min(maxRows, arr.size()); i++) {
            JsonNode r = arr.get(i);
            double netInc = r.path("netIncome").path("raw").asDouble(
                    r.path("netIncomeApplicableToCommonShares").path("raw").asDouble(0));
            double epsCalc = (sharesOut > 0 && netInc != 0) ? round2(netInc / sharesOut) : 0.0;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("fiscalDate", r.path("endDate").path("fmt").asText(""));
            row.put("revenue", r.path("totalRevenue").path("raw").asDouble(0));
            row.put("grossProfit", r.path("grossProfit").path("raw").asDouble(0));
            row.put("operatingIncome", r.path("operatingIncome").path("raw").asDouble(0));
            row.put("netIncome", netInc);
            row.put("ebitda", r.path("ebit").path("raw").asDouble(r.path("operatingIncome").path("raw").asDouble(0)));
            row.put("eps", epsCalc);
            rows.add(row);
        }
        return rows;
    }
}
