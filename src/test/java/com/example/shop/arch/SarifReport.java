package com.example.shop.arch;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.properties.HasSourceCodeLocation;
import com.tngtech.archunit.core.domain.SourceCodeLocation;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.EvaluationResult;
import com.tngtech.archunit.lang.ViolationHandler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Prototype: evaluates ArchUnit rules and writes a SARIF 2.1.0 log.
 * Violations already frozen by a FreezingArchRule are written with an "external" suppression.
 */
final class SarifReport {

    private record Location(String uri, int line) { }

    private record Result(String ruleId, String message, Location primary, Location related, boolean frozen) { }

    private record Rule(String id, String description) { }

    private final Path repoRoot;
    private final List<String> sourceRoots;
    private final List<Rule> rules = new ArrayList<>();
    private final List<Result> results = new ArrayList<>();

    SarifReport(Path repoRoot, List<String> sourceRoots) {
        this.repoRoot = repoRoot;
        this.sourceRoots = sourceRoots;
    }

    /** Evaluates the rule; when frozen is not null, violations that frozen does not report are marked as frozen. */
    void evaluate(String id, ArchRule rule, ArchRule frozen, JavaClasses classes) {
        rules.add(new Rule(id, rule.getDescription()));
        Set<String> open = null;
        if (frozen != null) {
            open = new LinkedHashSet<>();
            collect(frozen.evaluate(classes), open, null, id, false);
        }
        collect(rule.evaluate(classes), null, open, id, true);
    }

    private void collect(EvaluationResult result, Set<String> sink, Set<String> open, String id, boolean record) {
        result.handleViolations((Collection<Object> objects, String message) -> {
            if (sink != null) {
                sink.add(message);
            }
            if (!record) {
                return;
            }
            boolean frozen = open != null && !open.contains(message);
            Object first = objects.isEmpty() ? null : objects.iterator().next();
            results.add(new Result(id, message, primary(first), related(first), frozen));
        });
    }

    private Location primary(Object object) {
        if (object instanceof HasSourceCodeLocation located) {
            return toLocation(located.getSourceCodeLocation());
        }
        return null;
    }

    private Location related(Object object) {
        JavaClass target = null;
        if (object instanceof Dependency dependency) {
            target = dependency.getTargetClass();
        } else if (object instanceof JavaAccess<?> access) {
            target = access.getTargetOwner();
        }
        return target == null ? null : toLocation(target.getSourceCodeLocation());
    }

    private Location toLocation(SourceCodeLocation location) {
        JavaClass owner = location.getSourceClass();
        String file = location.getSourceFileName();
        String packagePath = owner.getPackageName().replace('.', '/');
        for (String root : sourceRoots) {
            String uri = root + "/" + (packagePath.isEmpty() ? "" : packagePath + "/") + file;
            if (Files.isRegularFile(repoRoot.resolve(uri))) {
                return new Location(uri, location.getLineNumber());
            }
        }
        return null;
    }

    private static final Pattern PACKAGE_PREFIX = Pattern.compile("\\b(?:[a-z_][\\w$]*\\.)+(?=[A-Z])");
    private static final Pattern SOURCE_SUFFIX = Pattern.compile("\\s+in \\([^()]*\\.java:\\d+\\)$");

    /**
     * One readable sentence for the finding title: the rule id and ArchUnit's message without packages, angle brackets
     * or the trailing "in (File.java:N)", which the SARIF location already carries. For example
     * {@code Method <com.example.shop.controller.OrderController.get(java.lang.String)> calls method <...>
     * in (OrderController.java:14)} becomes {@code LAYER-01: Method OrderController.get(String) calls method ...}.
     * The original message is kept in the result's {@code properties.archunitMessage}.
     */
    static String summary(String ruleId, String message) {
        String text = message.lines().findFirst().orElse("").strip();
        text = SOURCE_SUFFIX.matcher(text).replaceAll("");
        text = PACKAGE_PREFIX.matcher(text).replaceAll("");
        text = text.replace(".<init>", "").replace(".<clinit>", " static initializer");
        // Only the brackets ArchUnit puts around a whole symbol, so generic types such as List<String> survive.
        text = text.replaceAll("(^|\\s)<(.+?)>(?=\\s|$)", "$1$2");
        return ruleId + ": " + text;
    }

    void write(Path out) throws IOException {
        StringBuilder json = new StringBuilder();
        json.append("{\n  \"$schema\": \"https://json.schemastore.org/sarif-2.1.0.json\",\n  \"version\": \"2.1.0\",\n");
        json.append("  \"runs\": [{\n    \"tool\": {\"driver\": {\"name\": \"ArchUnit\", \"version\": ")
            .append(str(archUnitVersion()))
            .append(", \"informationUri\": \"https://www.archunit.org\", \"rules\": [");
        for (int i = 0; i < rules.size(); i++) {
            Rule rule = rules.get(i);
            json.append(i == 0 ? "\n" : ",\n").append("      {\"id\": ").append(str(rule.id()))
                .append(", \"shortDescription\": {\"text\": ").append(str(rule.description())).append("}}");
        }
        json.append("\n    ]}},\n    \"results\": [");
        for (int i = 0; i < results.size(); i++) {
            Result result = results.get(i);
            json.append(i == 0 ? "\n" : ",\n").append("      {\"ruleId\": ").append(str(result.ruleId()))
                .append(", \"ruleIndex\": ").append(ruleIndex(result.ruleId()))
                .append(", \"level\": \"error\", \"message\": {\"text\": ")
                .append(str(summary(result.ruleId(), result.message()))).append("}")
                .append(", \"properties\": {\"archunitMessage\": ").append(str(result.message())).append("}");
            if (result.primary() != null) {
                json.append(", \"locations\": [").append(location(result.primary(), null)).append("]");
            }
            if (result.related() != null) {
                json.append(", \"relatedLocations\": [").append(location(result.related(), 1)).append("]");
            }
            if (result.frozen()) {
                json.append(", \"suppressions\": [{\"kind\": \"external\", \"justification\": \"Frozen by ArchUnit FreezingArchRule\"}]");
            }
            json.append("}");
        }
        json.append("\n    ]\n  }]\n}\n");
        Files.createDirectories(out.getParent());
        Files.writeString(out, json, StandardCharsets.UTF_8);
    }

    /**
     * Writes the manifest Archify uses to bind the report to the source: the scope is the source files of the imported
     * classes, hashed during the same build that compiled those classes.
     */
    void writeManifest(Path out, JavaClasses classes, String command) throws IOException {
        Set<String> scope = new TreeSet<>();
        for (JavaClass javaClass : classes) {
            Location location = toLocation(javaClass.getSourceCodeLocation());
            if (location != null) {
                scope.add(location.uri());
            }
        }
        StringBuilder rulesText = new StringBuilder();
        rules.forEach(rule -> rulesText.append(rule.id()).append('\n').append(rule.description()).append('\n'));
        StringBuilder json = new StringBuilder("{\n  \"schema_version\": 1,\n");
        json.append("  \"toolVersion\": ").append(str(archUnitVersion())).append(",\n");
        json.append("  \"configDigest\": ").append(str(sha256(rulesText.toString().getBytes(StandardCharsets.UTF_8)))).append(",\n");
        json.append("  \"scope\": {\"files\": [");
        int i = 0;
        for (String uri : scope) {
            json.append(i++ == 0 ? "" : ", ").append(str(uri));
        }
        json.append("], \"complete\": true},\n  \"files\": {");
        i = 0;
        for (String uri : scope) {
            json.append(i++ == 0 ? "\n    " : ",\n    ").append(str(uri)).append(": ")
                .append(str(sha256(Files.readAllBytes(repoRoot.resolve(uri)))));
        }
        json.append("\n  },\n  \"command\": ").append(str(command)).append(",\n  \"exitCode\": 0\n}\n");
        Files.createDirectories(out.getParent());
        Files.writeString(out, json, StandardCharsets.UTF_8);
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private int ruleIndex(String id) {
        for (int i = 0; i < rules.size(); i++) {
            if (rules.get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private static String location(Location location, Integer relatedId) {
        StringBuilder json = new StringBuilder("{");
        if (relatedId != null) {
            json.append("\"id\": ").append(relatedId).append(", ");
        }
        json.append("\"physicalLocation\": {\"artifactLocation\": {\"uri\": ").append(str(location.uri())).append("}");
        if (location.line() > 0) {
            json.append(", \"region\": {\"startLine\": ").append(location.line()).append("}");
        }
        return json.append("}}").toString();
    }

    private static String archUnitVersion() {
        String version = ArchRule.class.getPackage().getImplementationVersion();
        return version == null ? "unknown" : version;
    }

    private static String str(String value) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }
}
