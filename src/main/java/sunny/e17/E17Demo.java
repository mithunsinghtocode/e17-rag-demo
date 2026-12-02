package sunny.e17;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** A deterministic evidence-gate demo. All device and manual data is fictional. */
public final class E17Demo {
    private static final Pattern ERROR_CODE = Pattern.compile("\\bE[0-9]+\\b", Pattern.CASE_INSENSITIVE);
    private static final Comparator<ManualSection> RANK =
            Comparator.comparingInt(ManualSection::demoRank).reversed()
                    .thenComparing(s -> s.citation().manualId())
                    .thenComparingInt(s -> s.citation().page());

    record Device(String model, String revision) {
        Device {
            model = model.strip().toUpperCase(Locale.ROOT);
            revision = revision.strip().toUpperCase(Locale.ROOT);
        }
    }

    enum Edition { ACTIVE, SUPERSEDED }

    record Citation(String manualId, int page) {
        @Override public String toString() { return manualId + "#page=" + page; }
    }

    record ManualSection(Device device, Edition edition, Citation citation, String errorCode,
                         String passage, String step, int demoRank) {
        boolean appliesTo(Device confirmed) {
            return edition == Edition.ACTIVE && device.equals(confirmed);
        }
    }

    sealed interface Decision permits Answered, NeedsClarification, Abstained { }

    record Answered(String step, Citation citation) implements Decision { }

    enum Clarification {
        DEVICE("Please confirm the model and hardware revision."),
        ERROR_CODE("Please confirm one error code.");
        final String message;
        Clarification(String message) { this.message = message; }
    }

    enum Abstention {
        NO_MATCH("No passage matched the error code."),
        NO_APPLICABLE_EVIDENCE("No applicable active passage was found."),
        CONFLICT("Applicable passages conflict; refer to support."),
        UNSUPPORTED_STEP("The retrieved passage does not support the step.");
        final String message;
        Abstention(String message) { this.message = message; }
    }

    record NeedsClarification(Clarification reason) implements Decision { }
    record Abstained(Abstention reason) implements Decision { }

    static List<ManualSection> fixture() {
        return List.of(
                section("SUNNY-100", "R2", Edition.ACTIVE, "sunny-100-r2-current", 7, "E17",
                        "Pause the machine and check whether the removable reservoir is seated correctly.", 0),
                section("SUNNY-200", "R1", Edition.ACTIVE, "sunny-200-r1-current", 9, "E17",
                        "Hold the blue button to clear the prompt.", 2),
                section("SUNNY-100", "R2", Edition.SUPERSEDED, "sunny-100-r2-retired", 5, "E17",
                        "Use the former reset switch procedure.", 1),
                section("SUNNY-100", "R1", Edition.ACTIVE, "sunny-100-r1-current", 5, "E17",
                        "Pause the machine and read the status indicator.", 1),
                section("SUNNY-100", "R2", Edition.ACTIVE, "sunny-100-r2-current", 8, "E21",
                        "Pause the machine and inspect the display for a secondary code.", 0)
        );
    }

    private static ManualSection section(String model, String revision, Edition edition, String id,
                                         int page, String errorCode, String step, int demoRank) {
        return new ManualSection(new Device(model, revision), edition, new Citation(id, page),
                errorCode, errorCode + ": " + step, step, demoRank);
    }

    static Optional<String> oneErrorCode(String question) {
        var codes = ERROR_CODE.matcher(question).results()
                .map(m -> m.group().toUpperCase(Locale.ROOT)).distinct().limit(2).toList();
        return codes.size() == 1 ? Optional.of(codes.getFirst()) : Optional.empty();
    }

    static List<ManualSection> search(String errorCode, List<ManualSection> candidates) {
        return candidates.stream().filter(s -> s.errorCode().equals(errorCode)).sorted(RANK).toList();
    }

    static List<ManualSection> applicable(Device device, List<ManualSection> sections) {
        return sections.stream().filter(s -> s.appliesTo(device)).toList();
    }

    static Decision baseline(String question, List<ManualSection> sections) {
        var hits = oneErrorCode(question).map(code -> search(code, sections)).orElseGet(List::of);
        return hits.isEmpty() ? new Abstained(Abstention.NO_MATCH) : extract(hits.getFirst());
    }

    static Decision grounded(String question, Optional<Device> device, List<ManualSection> sections) {
        if (device.isEmpty() || device.get().model().isBlank() || device.get().revision().isBlank()) {
            return new NeedsClarification(Clarification.DEVICE);
        }
        var code = oneErrorCode(question);
        if (code.isEmpty()) return new NeedsClarification(Clarification.ERROR_CODE);

        var hits = search(code.get(), applicable(device.get(), sections));
        if (hits.isEmpty()) return new Abstained(Abstention.NO_APPLICABLE_EVIDENCE);
        if (hits.stream().map(ManualSection::step).distinct().count() > 1) {
            return new Abstained(Abstention.CONFLICT);
        }

        var answer = extract(hits.getFirst());
        return supports(answer, hits) ? answer : new Abstained(Abstention.UNSUPPORTED_STEP);
    }

    static boolean supports(Answered answer, List<ManualSection> evidence) {
        // Canonical string check for this fixture only; not general entailment.
        return evidence.stream().anyMatch(section -> section.citation().equals(answer.citation())
                && section.step().equals(answer.step()) && section.passage().contains(answer.step()));
    }

    private static Answered extract(ManualSection section) {
        return new Answered(section.step(), section.citation());
    }

    record Request(String question, Optional<Device> device) {
        static Request parse(String[] args) {
            String question = null, model = null, revision = null;
            for (int i = 0; i < args.length; i++) {
                switch (args[i]) {
                    case "--model" -> {
                        if (model != null) throw new IllegalArgumentException("Repeated --model.");
                        model = optionValue(args, ++i, "--model");
                    }
                    case "--revision" -> {
                        if (revision != null) throw new IllegalArgumentException("Repeated --revision.");
                        revision = optionValue(args, ++i, "--revision");
                    }
                    default -> {
                        if (args[i].startsWith("--") || question != null) {
                            throw new IllegalArgumentException("Expected one question and the model/revision options.");
                        }
                        question = args[i];
                    }
                }
            }
            var device = model == null || revision == null
                    ? Optional.<Device>empty() : Optional.of(new Device(model, revision));
            return new Request(question == null ? "What does E17 mean?" : question, device);
        }

        private static String optionValue(String[] args, int index, String name) {
            if (index == args.length || args[index].startsWith("--")) {
                throw new IllegalArgumentException("Missing value for " + name + ".");
            }
            return args[index];
        }
    }

    static String format(Decision decision) {
        return switch (decision) {
            case Answered a -> "answered | " + a.step() + " [" + a.citation() + "]";
            case NeedsClarification c -> "clarify | " + c.reason().message;
            case Abstained a -> "abstained | " + a.reason().message;
        };
    }

    public static void main(String[] args) {
        if (args.length == 1 && ("--help".equals(args[0]) || "-h".equals(args[0]))) {
            System.out.println("Usage: java E17Demo.java [question] [--model MODEL --revision REVISION]");
            System.out.println("Omit the device options to see the evidence gate ask for clarification.");
            return;
        }
        try {
            var request = Request.parse(args);
            var sections = fixture();
            System.out.println("baseline: " + format(baseline(request.question(), sections)));
            System.out.println("grounded: " + format(grounded(request.question(), request.device(), sections)));
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(2);
        }
    }
}
