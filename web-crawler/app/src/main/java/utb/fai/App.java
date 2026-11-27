package utb.fai;

import java.io.PrintStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

public class App {

	public static void main(String[] args) {
		if (args.length < 1) {
			System.err.println("Missing parameter - start URL");
			return;
		}

		int maxDepth = 2;
		int debugLevel = 0;
		try {
			if (args.length > 1)
				maxDepth = Integer.parseInt(args[1]);
			if (args.length > 2)
				debugLevel = Integer.parseInt(args[2]);
		} catch (NumberFormatException e) {
			System.err.println("Invalid number in parameters, using defaults");
		}

		try {
			String start = args[0].trim();
			if (!start.matches("(?i)^https?://.*"))
				start = "http://" + start;
			URI startUri = new URI(start);
			Crawler crawler = new Crawler(maxDepth, debugLevel);
			crawler.crawl(startUri);

			// vysledok - 20 najcastejsich slov zostupne (v UTF-8 kvoli diakritike)
			PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
			List<Map.Entry<String, Integer>> top = crawler.getTopWords(20);
			for (Map.Entry<String, Integer> e : top) {
				out.println(e.getKey() + ";" + e.getValue());
			}
			out.flush();
		} catch (Exception e) {
			System.err.println("Unhandled exception, exiting...");
			e.printStackTrace();
		}
	}
}