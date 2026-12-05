package utb.fai;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Phaser;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

public class Crawler {

    private static final int THREADS = 16;
    private static final int TIMEOUT_MS = 10000; // timeout pre jednu stranku
    private static final long MAX_RUN_SECONDS = 120; // poistka proti nekonecnemu behu

    private final int maxDepth;
    private final int debugLevel;

    // mnozina navstivenych URI (podla zadania ConcurrentHashMap)
    private final ConcurrentHashMap<URI, Boolean> visitedURIs = new ConcurrentHashMap<>();
    // tabulka cetnosti slov (HashMap - rovnake poradie slov s rovnakym poctom ako referencny crawler)
    private final Map<String, Integer> wordCounts = Collections.synchronizedMap(new HashMap<>());

    // daemon vlakna - po vyprsani limitu nebrania ukonceniu programu
    private final ExecutorService executor = Executors.newFixedThreadPool(THREADS, r -> {
        Thread t = new Thread(r);
        t.setDaemon(true);
        return t;
    });
    // pocita rozpracovane ulohy - main caka, kym neskoncia vsetky
    private final Phaser phaser = new Phaser(1);

    public Crawler(int maxDepth, int debugLevel) {
        this.maxDepth = maxDepth;
        this.debugLevel = debugLevel;
    }

    public void crawl(URI startUri) {
        submit(new URIinfo(normalize(startUri), 0));
        try {
            int phase = phaser.arrive();
            phaser.awaitAdvanceInterruptibly(phase, MAX_RUN_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            System.err.println("Time limit reached, printing partial results");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        executor.shutdownNow();
    }

    private void submit(URIinfo info) {
        if (info.uri == null || info.depth > maxDepth)
            return;
        // putIfAbsent je atomicke - kazdu stranku spracuje len jedno vlakno
        if (visitedURIs.putIfAbsent(info.uri, Boolean.TRUE) != null)
            return;

        phaser.register();
        try {
            executor.submit(() -> {
                try {
                    processPage(info);
                } finally {
                    phaser.arriveAndDeregister();
                }
            });
        } catch (Exception e) { // executor uz bol vypnuty
            phaser.arriveAndDeregister();
        }
    }

    private void processPage(URIinfo info) {
        String url = info.uri.toString();
        System.err.println("Analyzing " + url + " (depth " + info.depth + ")");
        try {
            Connection.Response response = Jsoup.connect(url)
                    .timeout(TIMEOUT_MS)
                    .followRedirects(true)
                    .maxBodySize(5 * 1024 * 1024)
                    .execute(); // vyhodi vynimku, ak to nie je HTML

            // kodovanie: najprv z HTTP hlavicky (Content-Type: ...; charset=...)
            String charset = response.charset();
            byte[] body = response.bodyAsBytes();
            // ak charset v hlavicke nie je, posleme null a JSoup ho zisti
            // zo znacky <meta charset> / <meta http-equiv>, inak pouzije UTF-8
            Document doc = Jsoup.parse(new ByteArrayInputStream(body), charset, response.url().toString());

            if (debugLevel > 0)
                System.err.println("  charset: " + (charset != null ? charset : "from META -> " + doc.charset()));

            countWords(doc);

            if (info.depth < maxDepth) {
                for (Element link : doc.select("a[href], frame[src], iframe[src]")) {
                    String abs = link.hasAttr("href") ? link.absUrl("href") : link.absUrl("src");
                    URI uri = toUri(abs);
                    if (uri != null)
                        submit(new URIinfo(uri, info.depth + 1));
                }
            }
        } catch (Exception e) {
            System.err.println("Error loading " + url + ": " + e.getMessage());
        }
    }

    private void countWords(Document doc) {
        // len text citatelny uzivatelom (bez znaciek, skriptov a stylov)
        Element body = doc.body();
        String text = (body != null ? body.text() : doc.text());
        for (String word : text.split("\\s+")) {
            if (!word.isEmpty())
                wordCounts.merge(word, 1, Integer::sum);
        }
    }

    private URI toUri(String abs) {
        if (abs == null || abs.isEmpty())
            return null;
        try {
            URI uri = new URI(abs.trim().replace(" ", "%20"));
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https")))
                return null; // mailto:, javascript:, ...
            return normalize(uri);
        } catch (Exception e) {
            if (debugLevel > 1)
                System.err.println("Invalid URI: " + abs);
            return null;
        }
    }

    // odstrani #fragment a doplni "/" k holej domene, aby sa stranky neopakovali
    private URI normalize(URI uri) {
        try {
            String path = uri.getRawPath();
            if (path == null || path.isEmpty())
                path = "/";
            String query = uri.getRawQuery();
            return new URI(uri.getScheme().toLowerCase(Locale.ROOT) + "://" + uri.getRawAuthority()
                    + path + (query != null ? "?" + query : ""));
        } catch (Exception e) {
            return uri;
        }
    }

    public List<Map.Entry<String, Integer>> getTopWords(int n) {
        List<Map.Entry<String, Integer>> list;
        synchronized (wordCounts) {
            list = new ArrayList<>(wordCounts.entrySet());
        }
        list.sort((a, b) -> b.getValue().compareTo(a.getValue()));
        return list.subList(0, Math.min(n, list.size()));
    }
}