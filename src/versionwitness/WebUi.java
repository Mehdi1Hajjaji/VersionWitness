package versionwitness;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Local browser view. The verification engine remains the single source of truth. */
final class WebUi {
    private static final String STYLE = """
        :root{color-scheme:dark;font-family:Inter,system-ui,-apple-system,Segoe UI,sans-serif;background:#0d141a;color:#ecf4f3}
        *{box-sizing:border-box}body{margin:0;background:radial-gradient(circle at 75% 4%,#19343b 0,transparent 35%),#0d141a;min-height:100vh}
        .wrap{max-width:1160px;margin:auto;padding:38px 28px 70px}.brand{font-size:13px;font-weight:800;letter-spacing:.21em;color:#72ddc8}
        .eyebrow{font-size:12px;letter-spacing:.16em;color:#8da7a9;margin-top:45px;text-transform:uppercase}
        h1{max-width:770px;font-size:clamp(36px,5vw,62px);line-height:1.04;letter-spacing:-.055em;margin:12px 0 16px}
        .lead{max-width:700px;color:#a8bdc2;line-height:1.7;font-size:17px;margin:0 0 28px}
        .switches{display:flex;flex-wrap:wrap;gap:10px;margin-bottom:26px}.switches a{color:#d7e6e7;text-decoration:none;border:1px solid #3a555c;border-radius:10px;padding:12px 17px;font-weight:650;font-size:14px}
        .switches a:hover,.switches a.active{background:#234e50;border-color:#76d8c6;color:white}
        .grid{display:grid;grid-template-columns:1.3fr .9fr;gap:20px;align-items:start}.panel{background:#172229;border:1px solid #30444b;border-radius:18px;padding:25px;box-shadow:0 16px 55px #0003}
        .kicker{color:#88a7a9;text-transform:uppercase;letter-spacing:.16em;font-size:11px;font-weight:700}.verdict{margin:12px 0 8px;font-size:27px;font-weight:800;letter-spacing:-.035em}
        .good{color:#83e5cd}.bad{color:#ff9f91}.reason{color:#c6d6d7;line-height:1.6;margin:0 0 22px;overflow-wrap:anywhere}
        .events{display:grid;gap:9px}.event{display:grid;grid-template-columns:35px 1fr auto;gap:13px;align-items:center;background:#111b20;border:1px solid #2b3d42;border-radius:12px;padding:13px 15px}
        .event.fail{border-color:#ad635c;background:#342523}.num{font-family:ui-monospace,monospace;color:#85a6a8}.event strong{font-size:13px;display:block;margin-bottom:4px}.event span{font-size:12px;color:#a3b9ba}.digest{font-family:ui-monospace,monospace;color:#7ad5c1;font-size:12px}
        .small{font-size:12px;color:#91aaa9;line-height:1.6;margin-top:16px}.panel h2{font-size:20px;margin:8px 0 20px;letter-spacing:-.03em}
        label{display:block;color:#a7bec0;font-size:12px;font-weight:700;margin:14px 0 6px}input{width:100%;background:#0d161b;border:1px solid #40565b;border-radius:8px;color:#e8f4f1;padding:12px;font:12px ui-monospace,monospace;outline:none}
        input:focus{border-color:#80dcc8}button{width:100%;margin-top:20px;background:#80e0cb;color:#102223;border:0;border-radius:9px;padding:13px;font-size:14px;font-weight:800;cursor:pointer}button:hover{background:#a2eedb}
        .note{border-left:2px solid #64cbb9;padding-left:13px;color:#9bb3b4;font-size:12px;line-height:1.7;margin-top:20px}
        footer{margin-top:30px;color:#749094;font-size:12px;line-height:1.6}
        @media(max-width:850px){.grid{grid-template-columns:1fr}.wrap{padding:26px 18px 50px}.event{grid-template-columns:29px 1fr}.digest{grid-column:2}}
        """;

    private final Demo.Bundle demo;
    private final String token;

    private WebUi(Demo.Bundle demo, String token) {
        this.demo = demo;
        this.token = token;
    }

    static void launch() throws Exception {
        Demo.Bundle demo = Demo.create(Path.of("build", "ui-demo"));
        byte[] secret = new byte[24];
        new SecureRandom().nextBytes(secret);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        WebUi ui = new WebUi(demo, token);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ui::handle);
        server.start();
        System.out.println("VersionWitness is ready. Open this local address in your browser:");
        System.out.println("http://127.0.0.1:" + server.getAddress().getPort() + "/?token=" + token);
        System.out.println("Press Ctrl+C to stop the local server.");
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            if (!exchange.getRequestURI().getPath().equals("/")
                    && !exchange.getRequestURI().getPath().equals("/verify")) {
                send(exchange, 404, "Not found");
                return;
            }
            String method = exchange.getRequestMethod();
            if (method.equals("GET") && exchange.getRequestURI().getPath().equals("/")) {
                Map<String, String> query = params(exchange.getRequestURI().getRawQuery());
                if (!token.equals(query.get("token"))) {
                    send(exchange, 403, "Forbidden");
                    return;
                }
                boolean stale = "stale".equals(query.get("case"));
                Path packet = stale ? demo.stalePacket() : demo.validPacket();
                Path document = stale ? demo.revision() : demo.original();
                Verifier.Result result = Verifier.verify(packet, demo.registry(), document, demo.trustHash());
                send(exchange, 200, page(packet, demo.registry(), document, demo.trustHash(), result, stale));
                return;
            }
            if (method.equals("POST") && exchange.getRequestURI().getPath().equals("/verify")) {
                int length = Integer.parseInt(exchange.getRequestHeaders().getFirst("Content-Length"));
                if (length < 0 || length > 16384) {
                    send(exchange, 413, "Form is too large");
                    return;
                }
                byte[] body = exchange.getRequestBody().readNBytes(length);
                if (body.length != length) {
                    send(exchange, 400, "Incomplete form");
                    return;
                }
                Map<String, String> form = params(new String(body, StandardCharsets.UTF_8));
                if (!token.equals(form.get("token"))) {
                    send(exchange, 403, "Forbidden");
                    return;
                }
                Path packet = Path.of(form.getOrDefault("packet", ""));
                Path registry = Path.of(form.getOrDefault("registry", ""));
                Path document = Path.of(form.getOrDefault("document", ""));
                String pin = form.getOrDefault("pin", "");
                Verifier.Result result = Verifier.verify(packet, registry, document, pin);
                send(exchange, 200, page(packet, registry, document, pin, result, false));
                return;
            }
            send(exchange, 405, "Method not allowed");
        } catch (Exception problem) {
            send(exchange, 400, "Invalid request");
        } finally {
            exchange.close();
        }
    }

    private static Map<String, String> params(String raw) {
        Map<String, String> result = new HashMap<>();
        if (raw == null || raw.isEmpty()) return result;
        for (String part : raw.split("&")) {
            String[] pair = part.split("=", 2);
            String key = URLDecoder.decode(pair[0], StandardCharsets.UTF_8);
            String value = URLDecoder.decode(pair.length == 2 ? pair[1] : "", StandardCharsets.UTF_8);
            result.put(key, value);
        }
        return result;
    }

    private static void send(HttpExchange exchange, int code, String body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("Referrer-Policy", "no-referrer");
        exchange.getResponseHeaders().set("Content-Security-Policy",
                "default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; base-uri 'none'");
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(code, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    private String page(Path packet, Path registry, Path document, String pin,
                        Verifier.Result result, boolean stale) {
        StringBuilder output = new StringBuilder();
        output.append("<!doctype html><html lang='fr'><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<title>VersionWitness - décisions vérifiables</title><style>")
                .append(STYLE).append("</style></head><body><main class='wrap'>")
                .append("<div class='brand'>VERSIONWITNESS</div>")
                .append("<div class='eyebrow'>Cryptographie appliquée · Conception objet · Processus métier</div>")
                .append("<h1>Une signature valide.<br>Mais sur quelle version&nbsp;?</h1>")
                .append("<p class='lead'>Une révision peut rendre deux approbations cryptographiquement valides "
                        + "mais inutilisables pour la version finale. Vérifiez le document, les acteurs "
                        + "et le parcours ensemble.</p>")
                .append("<nav class='switches'><a class='").append(stale ? "" : "active")
                .append("' href='/?token=").append(token).append("&amp;case=valid'>Parcours valide</a>")
                .append("<a class='").append(stale ? "active" : "")
                .append("' href='/?token=").append(token).append("&amp;case=stale'>Révision sans nouvel accord</a></nav>")
                .append("<div class='grid'><section class='panel' aria-live='polite'>")
                .append("<div class='kicker'>Résultat du vérificateur</div>")
                .append("<div class='verdict ")
                .append(result.valid() ? "good'>DOSSIER VALIDÉ" : "bad'>DOSSIER REFUSÉ")
                .append("</div><p class='reason'>")
                .append(html(result.valid() ? "La version finale correspond au document présenté. Signatures, rôles et transitions sont cohérents."
                        : explain(result.reason()))).append("</p><div class='events'>");
        appendTrace(output, packet, result);
        output.append("</div><p class='small'>Les événements affichés décrivent le journal. "
                + "Seul le verdict ci-dessus établit si l'ensemble du dossier est valide.</p></section>")
                .append("<section class='panel'><div class='kicker'>Vérification locale</div><h2>Vos fichiers</h2>")
                .append("<form method='post' action='/verify'>")
                .append("<input type='hidden' name='token' value='").append(token).append("'>")
                .append(input("Journal signé", "packet", packet.toString()))
                .append(input("Registre des clés publiques", "registry", registry.toString()))
                .append(input("Document présenté", "document", document.toString()))
                .append(input("SHA-256 du registre de confiance", "pin", pin))
                .append("<button type='submit'>Vérifier le dossier</button></form>")
                .append("<div class='note'>Les chemins désignent des fichiers sur cet ordinateur. "
                        + "Dans les deux exemples, le registre et son empreinte sont générés ensemble. "
                        + "Pour un dossier réel, l'empreinte doit venir d'un canal indépendant.</div></section></div>")
                .append("<footer>Prototype local en lecture seule · exemples fictifs · aucune donnée envoyée "
                        + "vers un serveur distant · ceci n'est pas une signature électronique légale.</footer>")
                .append("</main></body></html>");
        return output.toString();
    }

    private static String input(String title, String name, String value) {
        return "<label for='" + name + "'>" + title + "</label><input id='" + name
                + "' name='" + name + "' value='" + html(value) + "' required>";
    }

    private static void appendTrace(StringBuilder output, Path packet, Verifier.Result result) {
        try {
            if (Files.size(packet) > 1024 * 1024) return;
            List<String> lines = Files.readAllLines(packet, StandardCharsets.UTF_8);
            for (int i = 1; i < lines.size(); i++) {
                try {
                    Event event = Event.parse(lines.get(i));
                    boolean failure = !result.valid() && result.event() == i;
                    output.append("<div class='event").append(failure ? " fail" : "")
                            .append("'><span class='num'>").append(String.format("%02d", i))
                            .append("</span><div><strong>").append(html(event.kind.name().replace('_', ' ')))
                            .append("</strong><span>acteur : ").append(html(event.actor))
                            .append(failure ? " · premier refus" : "")
                            .append("</span></div><div class='digest'>SHA-256 ")
                            .append(event.documentHash, 0, 12).append("…</div></div>");
                } catch (Exception ignored) {
                    output.append("<div class='event fail'>Événement illisible</div>");
                }
            }
        } catch (Exception ignored) {
            output.append("<div class='event fail'>Journal non lisible</div>");
        }
    }

    private static String html(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static String explain(String reason) {
        return switch (reason) {
            case "current document version lacks both fresh approvals" ->
                    "La version actuelle ne possède pas les deux approbations requises après sa dernière révision.";
            case "provided document does not match finalized version" ->
                    "Les octets du document présenté ne correspondent pas à la version finalisée.";
            case "trust registry hash differs from independently pinned hash" ->
                    "Le registre des clés ne correspond pas à l'empreinte de confiance attendue.";
            case "invalid Ed25519 signature" -> "Une signature Ed25519 du journal est invalide.";
            case "workflow did not reach FINALIZE" -> "Le parcours ne contient pas de décision finale valide.";
            default -> reason;
        };
    }
}
