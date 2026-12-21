package com.mintwise.llm.ollama;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A pretend Ollama for unit tests, on a free port of localhost. It answers every request with the
 * status and body the test sets, and remembers the JSON bodies it received, so a test can check
 * exactly what OllamaLlmClient sends ("think": false, the query prefix, ...).
 * <p>
 * Built on the HTTP server that comes with the JDK (com.sun.net.httpserver), so it works for both
 * the blocking RestClient and the streaming WebClient without any extra library.
 */
final class FakeOllamaServer implements AutoCloseable {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final HttpServer server;

	private final List<RecordedRequest> requests = new ArrayList<>();

	private volatile int status = 200;

	private volatile String contentType = "application/json";

	private volatile String body = "{}";

	private volatile Duration delay = Duration.ZERO;

	/** One request as the server received it. */
	record RecordedRequest(String path, JsonNode json) {
	}

	FakeOllamaServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", this::handle);
		server.start();
	}

	String baseUrl() {
		return "http://127.0.0.1:" + server.getAddress().getPort();
	}

	/** Every following request gets this answer. */
	void respond(int status, String contentType, String body) {
		this.status = status;
		this.contentType = contentType;
		this.body = body;
	}

	/** Wait this long before answering, to test the read timeout. */
	void delayAnswers(Duration delay) {
		this.delay = delay;
	}

	synchronized RecordedRequest lastRequest() {
		return requests.getLast();
	}

	private void handle(HttpExchange exchange) throws IOException {
		String received = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
		synchronized (this) {
			requests.add(new RecordedRequest(exchange.getRequestURI().getPath(), JSON.readTree(received)));
		}
		try {
			Thread.sleep(delay);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", contentType);
		try {
			exchange.sendResponseHeaders(status, bytes.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(bytes);
			}
		}
		catch (IOException clientGaveUp) {
			// The client timed out and closed the connection first: nothing left to do.
		}
	}

	@Override
	public void close() {
		server.stop(0);
	}

}
