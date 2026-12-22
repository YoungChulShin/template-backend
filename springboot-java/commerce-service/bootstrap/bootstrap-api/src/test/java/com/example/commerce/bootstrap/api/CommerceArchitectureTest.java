package com.example.commerce.bootstrap.api;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("상품·주문 서비스 아키텍처")
class CommerceArchitectureTest {
    private static final String BASE_PACKAGE = "com.example.commerce";
    private static final String APPLICATION = BASE_PACKAGE + ".application..";
    private static final String DOMAIN = BASE_PACKAGE + ".application.domain..";
    private static final String ERROR_SUPPORT = BASE_PACKAGE + ".application.support.error..";
    private static final String PORT = BASE_PACKAGE + ".application.port..";
    private static final String PAGE_SUPPORT = BASE_PACKAGE + ".application.support.page..";
    private static final DescribedPredicate<JavaClass> SPRING_DATA_MAPPING_ANNOTATIONS = resideInAnyPackage(
                    "org.springframework.data.annotation..", "org.springframework.data.relational.core.mapping..")
            .and(DescribedPredicate.describe("are annotations", JavaClass::isAnnotation));
    /** 다른 애그리거트를 ID로 참조하는 타입. Spring Data JDBC에서 도메인이 쓸 수 있는 유일한 타입이다. */
    private static final DescribedPredicate<JavaClass> AGGREGATE_REFERENCE = DescribedPredicate.describe(
            "AggregateReference",
            javaClass -> javaClass.getName().equals("org.springframework.data.jdbc.core.mapping.AggregateReference"));

    private static final String SERVICE = BASE_PACKAGE + ".application.service..";
    private static final String ADAPTER = BASE_PACKAGE + ".adapter..";
    private static final String BOOTSTRAP = BASE_PACKAGE + ".bootstrap..";

    private static final JavaClasses PRODUCTION_CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(BASE_PACKAGE);

    @Test
    @DisplayName("애플리케이션의 최상위 패키지는 domain, port, service, support뿐이다")
    void applicationHasOnlyAllowedTopLevelPackages() {
        classes()
                .that()
                .resideInAPackage(APPLICATION)
                .should()
                .resideInAnyPackage(DOMAIN, PORT, SERVICE, BASE_PACKAGE + ".application.support..")
                .check(PRODUCTION_CLASSES);
    }

    @Test
    @DisplayName("도메인은 도메인, 오류 코드, 허용된 공통 도구, Spring Data 매핑 애너테이션과 AggregateReference에만 의존한다")
    void domainDependsOnlyOnDomainAndCommonUtilities() {
        classes()
                .that()
                .resideInAPackage(DOMAIN)
                .should()
                .onlyDependOnClassesThat(
                        resideInAnyPackage(DOMAIN, ERROR_SUPPORT, "java..", "lombok..", "org.springframework.util..")
                                .or(SPRING_DATA_MAPPING_ANNOTATIONS)
                                .or(AGGREGATE_REFERENCE))
                .check(PRODUCTION_CLASSES);
    }

    @Test
    @DisplayName("애플리케이션은 AggregateReference 외의 Spring Data 리포지토리·페이징 API와 JDBC 접근 API에 의존하지 않는다")
    void applicationDoesNotDependOnDataAccessApis() {
        noClasses()
                .that()
                .resideInAPackage(APPLICATION)
                .should()
                .dependOnClassesThat(resideInAnyPackage(
                                "org.springframework.data.domain..",
                                "org.springframework.data.repository..",
                                "org.springframework.data.jdbc..",
                                "org.springframework.jdbc..")
                        .and(DescribedPredicate.not(AGGREGATE_REFERENCE)))
                .check(PRODUCTION_CLASSES);
    }

    @Test
    @DisplayName("포트는 도메인, 포트와 허용된 공통 도구에만 의존한다")
    void portsDependOnlyOnDomainPortsAndCommonUtilities() {
        classes()
                .that()
                .resideInAPackage(PORT)
                .should()
                .onlyDependOnClassesThat()
                .resideInAnyPackage(DOMAIN, PORT, PAGE_SUPPORT, "java..", "lombok..", "org.springframework.util..")
                .check(PRODUCTION_CLASSES);
    }

    @Test
    @DisplayName("공통 페이징 타입은 Java 표준 라이브러리와 같은 패키지에만 의존한다")
    void pageSupportDependsOnlyOnJavaAndItsOwnPackage() {
        classes()
                .that()
                .resideInAPackage(PAGE_SUPPORT)
                .should()
                .onlyDependOnClassesThat()
                .resideInAnyPackage(PAGE_SUPPORT, "java..")
                .check(PRODUCTION_CLASSES);
    }

    @Test
    @DisplayName("애플리케이션은 어댑터와 실행점에 의존하지 않는다")
    void applicationDoesNotDependOnAdaptersOrBootstrap() {
        noClasses()
                .that()
                .resideInAPackage(APPLICATION)
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(ADAPTER, BOOTSTRAP)
                .check(PRODUCTION_CLASSES);
    }

    @Test
    @DisplayName("어댑터는 애플리케이션 서비스 구현체와 실행점에 의존하지 않는다")
    void adaptersDoNotDependOnServiceImplementationsOrBootstrap() {
        noClasses()
                .that()
                .resideInAPackage(ADAPTER)
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(SERVICE, BOOTSTRAP)
                .check(PRODUCTION_CLASSES);
    }

    @Test
    @DisplayName("진입 어댑터는 외부 연동 포트에 의존하지 않는다")
    void inAdaptersDoNotDependOnOutPorts() {
        noClasses()
                .that()
                .resideInAPackage(BASE_PACKAGE + ".adapter.in..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage(BASE_PACKAGE + ".application.port.out..")
                .check(PRODUCTION_CLASSES);
    }

    @Test
    @DisplayName("어댑터는 다른 어댑터를 직접 참조하지 않는다")
    void adaptersDoNotDependOnEachOther() {
        slices().matching(BASE_PACKAGE + ".adapter.(*).(*)..")
                .should()
                .notDependOnEachOther()
                .check(PRODUCTION_CLASSES);
    }

    @Test
    @DisplayName("도메인 패키지 사이에 순환 의존성이 없다")
    void domainPackagesAreFreeOfCycles() {
        slices().matching(BASE_PACKAGE + ".application.domain.(*)..")
                .should()
                .beFreeOfCycles()
                .check(PRODUCTION_CLASSES);
    }

    @Test
    @DisplayName("공유 도메인 모델은 개별 도메인 패키지에 의존하지 않는다")
    void sharedDomainDoesNotDependOnFeaturePackages() {
        classes()
                .that()
                .resideInAPackage(BASE_PACKAGE + ".application.domain.shared..")
                .should()
                .onlyDependOnClassesThat()
                .resideInAnyPackage(
                        BASE_PACKAGE + ".application.domain.shared..",
                        "java..",
                        "lombok..",
                        "org.springframework.util..")
                .check(PRODUCTION_CLASSES);
    }
}
