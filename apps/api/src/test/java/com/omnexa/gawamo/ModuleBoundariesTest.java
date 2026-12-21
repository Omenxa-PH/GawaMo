package com.omnexa.gawamo;

import java.util.Map;
import java.util.Set;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;

class ModuleBoundariesTest {
    private static final String ROOT = "com.omnexa.gawamo";
    private static final Map<String, Set<String>> ALLOWED = Map.of(
            "shared", Set.of(),
            "identity", Set.of(),
            "operations", Set.of(),
            "providers", Set.of("identity"),
            "catalog", Set.of("providers"),
            "booking", Set.of("identity", "providers", "catalog"),
            "messaging", Set.of("booking", "identity", "providers", "payments"),
            "payments", Set.of("booking", "identity"),
            "trust", Set.of("booking", "identity"));

    @Test
    void productionModulesUseOnlyAllowedPublicApis() {
        var classes = new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages(ROOT);
        assertThat(classes).isNotEmpty();
        slices().matching(ROOT + ".(*)..").should().beFreeOfCycles().check(classes);
        for (JavaClass source : classes) {
            String module = moduleOf(source);
            if (module.isEmpty()) {
                continue; // Spring composition root
            }
            assertThat(ALLOWED).containsKey(module);
            for (var dependency : source.getDirectDependenciesFromSelf()) {
                JavaClass target = dependency.getTargetClass();
                if (!target.getPackageName().startsWith(ROOT + ".")) {
                    continue;
                }
                String other = moduleOf(target);
                if (module.equals(other) || other.equals("shared")) {
                    continue;
                }
                assertThat(ALLOWED.get(module)).as(dependency.getDescription()).contains(other);
                assertThat(target.getPackageName() + ".").as(dependency.getDescription())
                        .startsWith(ROOT + "." + other + ".api.");
            }
        }
    }

    private static String moduleOf(JavaClass type) {
        return type.getPackageName().replaceFirst("^com\\.omnexa\\.gawamo\\.?", "").split("\\.")[0];
    }
}
