package com.example.ims.architecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.Service;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.properties.CanBeAnnotated.Predicates.annotatedWith;
import static com.tngtech.archunit.core.domain.properties.CanBeAnnotated.Predicates.metaAnnotatedWith;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.freeze.FreezingArchRule.freeze;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 계층 의존 방향 검사. 기존 위반은 src/test/resources/archunit_store 에 고정되어 있고 새 위반만 실패한다.
 * 위반을 고친 뒤 목록 줄이기: ./mvnw test -Dtest=LayerDependencyTest -Darchunit.freeze.store.default.allowStoreUpdate=true
 */
class LayerDependencyTest {

    private static final DescribedPredicate<JavaClass> CONTROLLERS =
            resideInAPackage("com.example.ims..")
                    .and(resideInAPackage("..controller..").or(metaAnnotatedWith(Controller.class))).as("controllers");
    private static final DescribedPredicate<JavaClass> SERVICES =
            resideInAPackage("..service..").or(annotatedWith(Service.class)).as("services");
    private static final DescribedPredicate<JavaClass> REPOSITORIES =
            assignableTo(org.springframework.data.repository.Repository.class)
                    .or(annotatedWith(org.springframework.stereotype.Repository.class)).as("repositories");

    private static JavaClasses classes;

    @BeforeAll
    static void importProductionClasses() {
        classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.example.ims");
        // 검사 대상이 비면 규칙이 늘 통과하므로 먼저 확인한다.
        assertThat(classes.stream().filter(CONTROLLERS)).isNotEmpty();
        assertThat(classes.stream().filter(SERVICES)).isNotEmpty();
        assertThat(classes.stream().filter(REPOSITORIES)).isNotEmpty();
    }

    @Test
    @DisplayName("컨트롤러는 리포지토리에 직접 의존하지 않는다")
    void controllersDoNotDependOnRepositories() {
        ArchRule rule = noClasses().that(CONTROLLERS).should().dependOnClassesThat(REPOSITORIES);
        freeze(rule).check(classes);
    }

    @Test
    @DisplayName("서비스는 컨트롤러에 의존하지 않는다")
    void servicesDoNotDependOnControllers() {
        ArchRule rule = noClasses().that(SERVICES).should().dependOnClassesThat(CONTROLLERS);
        freeze(rule).check(classes);
    }
}
