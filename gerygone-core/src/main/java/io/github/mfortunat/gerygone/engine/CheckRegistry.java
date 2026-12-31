package io.github.mfortunat.gerygone.engine;

import io.github.mfortunat.gerygone.Action;
import io.github.mfortunat.gerygone.Check;
import io.github.mfortunat.gerygone.GerygoneConfigurationException;
import io.github.mfortunat.gerygone.Sanitised;
import io.github.mfortunat.gerygone.Unsanitised;
import io.github.mfortunat.gerygone.spi.TextCheck;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.TreeMap;

/** Turns annotations into policies and refuses the ones that cannot be honoured. */
public final class CheckRegistry {

    private static final Map<String, String> MODULES =
            Map.of(Check.LOOKALIKES.name(), "gerygone-unicode", Check.HTML.name(), "gerygone-html");

    private final Map<String, TextCheck> checks = new TreeMap<>();

    public CheckRegistry(Iterable<? extends TextCheck> extensions) {
        for (var builtIn : BuiltInChecks.all()) {
            checks.put(builtIn.id(), builtIn);
        }
        for (var extension : extensions) {
            var previous = checks.putIfAbsent(extension.id(), extension);
            if (previous != null) {
                throw new GerygoneConfigurationException("Two checks have the id '%s': %s and %s"
                        .formatted(extension.id(), previous.getClass().getName(), extension.getClass().getName()));
            }
        }
    }

    /** Built-in checks plus those the service loader finds. */
    public static CheckRegistry load(ClassLoader loader) {
        return new CheckRegistry(ServiceLoader.load(TextCheck.class, loader));
    }

    public Policy policy(Sanitised annotation, String where) {
        var ids = new LinkedHashSet<String>();
        for (var check : annotation.checks()) {
            ids.add(check.name());
        }
        ids.addAll(List.of(annotation.custom()));
        if (ids.isEmpty()) {
            throw new GerygoneConfigurationException(
                    where + ": @Sanitised lists no checks. Use @Unsanitised(reason = ...) to opt a field out");
        }
        var resolved = new ArrayList<TextCheck>(ids.size());
        for (var id : ids) {
            resolved.add(resolve(id, annotation.onViolation(), where));
        }
        return new Policy(resolved, annotation.onViolation());
    }

    public Policy optOut(Unsanitised annotation, String where) {
        if (annotation.reason().isBlank()) {
            throw new GerygoneConfigurationException(where + ": @Unsanitised needs a reason");
        }
        return Policy.NONE;
    }

    private TextCheck resolve(String id, Action action, String where) {
        var check = checks.get(id);
        if (check == null) {
            var module = MODULES.get(id);
            throw new GerygoneConfigurationException(module == null
                    ? "%s: no check has the id '%s'. Known checks: %s".formatted(where, id, checks.keySet())
                    : "%s: %s needs the %s module on the class path".formatted(where, id, module));
        }
        // A check that only examines keys never cleans anything: keys are always rejected.
        if (action == Action.CLEAN && check.appliesToValues() && !check.canClean()) {
            throw new GerygoneConfigurationException(
                    "%s: %s cannot be used with CLEAN, because no cleaned value would be safe".formatted(where, id));
        }
        return check;
    }
}
