package com.example.shop.arch;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.freeze.FreezingArchRule;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

class ArchitectureSarifTest {

    @Test
    void writesSarif() throws Exception {
        JavaClasses classes = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.example.shop");

        ArchRule layers = layeredArchitecture().consideringOnlyDependenciesInLayers()
            .layer("Controller").definedBy("..controller..")
            .layer("Service").definedBy("..service..")
            .layer("Repository").definedBy("..repository..")
            .whereLayer("Controller").mayNotBeAccessedByAnyLayer()
            .whereLayer("Service").mayOnlyBeAccessedByLayers("Controller")
            .whereLayer("Repository").mayOnlyBeAccessedByLayers("Service");

        ArchRule clients = noClasses().that().resideInAPackage("..controller..")
            .should().dependOnClassesThat().resideInAPackage("..client..")
            .because("only services call external APIs");

        ArchRule naming = classes().that().resideInAPackage("..service..")
            .should().haveSimpleNameEndingWith("Service");

        SarifReport report = new SarifReport(Path.of("").toAbsolutePath(), List.of("src/main/java"));
        report.evaluate("LAYER-01", layers, null, classes);
        report.evaluate("CLIENT-01", clients, null, classes);
        report.evaluate("NAMING-01", naming, FreezingArchRule.freeze(naming), classes);
        report.write(Path.of("target/archunit.sarif"));
        report.writeManifest(Path.of("target/archunit.manifest.json"), classes, "mvn test");
    }
}
