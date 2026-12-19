package com.fms.hr_crm.architecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import jakarta.persistence.Entity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;

/**
 * Rules from CLAUDE.md, checked on every build so they can't drift:
 * modules talk only through {@code common.api}, constructor injection only, controllers never return
 * JPA entities, and outside HTTP calls go through Feign, not RestTemplate or WebClient.
 */
class ModuleArchitectureTest {

    private static final String[] MODULES = {"auth", "notification", "platform", "tenant", "ai"};
    private static JavaClasses classes;

    @BeforeAll
    static void importProductionClasses() {
        classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                // Module classes come from target/classes or, under `mvn verify`, from the module jars.
                // Test jars (the tenant test-jar) are left out like other test code.
                .withImportOption(location -> !location.contains("-tests.jar"))
                .importPackages("com.fms.hr_crm");
    }

    @Test
    void everyModuleIsOnTheClasspath() {
        for (var module : MODULES) {
            org.assertj.core.api.Assertions.assertThat(classes.containPackage("com.fms.hr_crm." + module))
                    .as("module %s imported", module).isTrue();
        }
    }

    @Test
    void commonDependsOnNoModule() { commonDependsOnNoModule.check(classes); }

    @Test
    void modulesUseEachOtherOnlyThroughCommonApi() {
        for (var module : MODULES) {
            moduleIsolated(module).check(classes);
        }
    }

    @Test
    void noFieldInjection() { noFieldInjection.check(classes); }

    @Test
    void noRestTemplateOrWebClient() { noRestTemplateOrWebClient.check(classes); }

    @Test
    void controllersNeverReturnEntities() { controllersNeverReturnEntities.check(classes); }

    private static final ArchRule commonDependsOnNoModule = noClasses()
            .that().resideInAPackage("com.fms.hr_crm.common..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.fms.hr_crm.auth..", "com.fms.hr_crm.notification..", "com.fms.hr_crm.platform..", "com.fms.hr_crm.tenant..", "com.fms.hr_crm.ai..",
                    "com.fms.hr_crm.app..")
            .because("common is shared by every module and must not know about them");

    private static final ArchRule noFieldInjection = noFields()
            .should().beAnnotatedWith(Autowired.class)
            .because("CLAUDE.md: constructor injection only");

    private static final ArchRule noRestTemplateOrWebClient = noClasses()
            .should().dependOnClassesThat().haveFullyQualifiedName("org.springframework.web.client.RestTemplate")
            .orShould().dependOnClassesThat().haveFullyQualifiedName("org.springframework.web.reactive.function.client.WebClient")
            .because("CLAUDE.md: outside APIs are called through Feign clients");

    private static final ArchRule controllersNeverReturnEntities = methods()
            .that().areDeclaredInClassesThat().areAnnotatedWith(RestController.class)
            .and().arePublic()
            .should(notExposeEntities())
            .because("CLAUDE.md: DTOs are separate from entities; never return JPA entities from controllers");

    private static ArchRule moduleIsolated(String module) {
        var others = java.util.Arrays.stream(MODULES)
                .filter(m -> !m.equals(module))
                .map(m -> "com.fms.hr_crm." + m + "..")
                .toArray(String[]::new);
        return noClasses()
                .that().resideInAPackage("com.fms.hr_crm." + module + "..")
                .should().dependOnClassesThat().resideInAnyPackage(others)
                .because("modules call each other only through interfaces in com.fms.hr_crm.common.api");
    }

    private static ArchCondition<JavaMethod> notExposeEntities() {
        DescribedPredicate<JavaClass> entity = new DescribedPredicate<>("a JPA entity") {
            @Override
            public boolean test(JavaClass type) {
                return type.isAnnotatedWith(Entity.class);
            }
        };
        return new ArchCondition<>("not return a JPA entity (directly or inside a generic type)") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                method.getReturnType().getAllInvolvedRawTypes().stream()
                        .filter(entity)
                        .forEach(type -> events.add(SimpleConditionEvent.violated(method,
                                method.getFullName() + " returns entity " + type.getName())));
            }
        };
    }
}
