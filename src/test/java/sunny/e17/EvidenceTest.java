package sunny.e17;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static sunny.e17.E17Demo.*;

final class EvidenceTest {
    private static final Device TARGET = new Device("sunny-100", "r2");
    private static final List<ManualSection> MANUALS = fixture();

    record Check(String name, Runnable run) { }

    public static void main(String[] args) {
        var checks = List.of(
                new Check("unrestricted lookup picks the wrong model", () -> {
                    var expected = new Citation("sunny-200-r1-current", 9);
                    equal(expected, ((Answered) baseline("E17", MANUALS)).citation());
                }),
                new Check("confirmed device finds the applicable manual", () -> {
                    var expected = new Citation("sunny-100-r2-current", 7);
                    equal(expected, ((Answered) guarded("E17")).citation());
                }),
                new Check("retired manuals and other revisions are excluded", () -> {
                    var hits = search("E17", applicable(TARGET, MANUALS));
                    equal(List.of(new Citation("sunny-100-r2-current", 7)),
                            hits.stream().map(ManualSection::citation).toList());
                }),
                new Check("missing revision asks for the label", () ->
                        equal(new NeedsClarification(Clarification.DEVICE),
                                grounded("E17", Request.parse(new String[]{"--model", "SUNNY-100"}).device(), MANUALS))),
                new Check("unknown error code abstains", () ->
                        equal(new Abstained(Abstention.NO_APPLICABLE_EVIDENCE), guarded("E99"))),
                new Check("two error codes trigger a follow-up", () ->
                        equal(new NeedsClarification(Clarification.ERROR_CODE), guarded("E17 or E21?"))),
                new Check("a real citation cannot support an unrelated claim", () -> {
                    var hits = search("E17", applicable(TARGET, MANUALS));
                    equal(false, supports(new Answered("Hold the blue button.", hits.getFirst().citation()), hits));
                }),
                new Check("conflicting active procedures abstain", () -> {
                    var rows = new ArrayList<>(MANUALS);
                    rows.add(new ManualSection(TARGET, Edition.ACTIVE, new Citation("another-active", 42),
                            "E17", "E17: Contradictory instruction.", "Contradictory instruction.", 1));
                    equal(new Abstained(Abstention.CONFLICT), grounded("E17", Optional.of(TARGET), rows));
                }),
                new Check("a missing passage body cannot support its own step field", () -> {
                    var broken = new ManualSection(TARGET, Edition.ACTIVE, new Citation("malformed", 20),
                            "E17", "E17: See support.", "Hold the blue button.", 0);
                    equal(new Abstained(Abstention.UNSUPPORTED_STEP),
                            grounded("E17", Optional.of(TARGET), List.of(broken)));
                })
        );
        for (var check : checks) {
            check.run().run();
            System.out.println("PASS " + check.name());
        }
        System.out.printf("%d evidence checks passed%n", checks.size());
    }

    private static Decision guarded(String question) {
        return grounded(question, Optional.of(TARGET), MANUALS);
    }

    private static void equal(Object expected, Object actual) {
        if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}
