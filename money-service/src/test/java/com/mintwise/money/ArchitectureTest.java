package com.mintwise.money;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.mintwise.money.goals.domain.GoalPlanCalculator;
import com.mintwise.money.spending.domain.SpendingSummaryCalculator;
import com.mintwise.money.transactions.domain.DedupHasher;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.GeneralCodingRules;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RestController;

/**
 * The layer rules of the money-service design, checked on the compiled classes. ArchUnit never
 * runs our code: it reads the .class files, builds a graph of "class A uses class B", and each
 * rule below searches that graph. A violation fails the build and names the class and the line.
 * <p>
 * Production code only ({@code DoNotIncludeTests}): JUnit tests use {@code @Autowired} fields and
 * reach into any layer on purpose. {@code com.mintwise} covers money-service and mintwise-common.
 */
@AnalyzeClasses(packages = "com.mintwise", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

	@ArchTest
	static final ArchRule apiDoesNotUseInfra = noClasses().that()
		.resideInAPackage("..api..")
		.should()
		.dependOnClassesThat()
		.resideInAPackage("..infra..")
		.because("controllers call services; only the domain layer talks to repositories");

	@ArchTest
	static final ArchRule domainDoesNotUseApi = noClasses().that()
		.resideInAPackage("..domain..")
		.should()
		.dependOnClassesThat()
		.resideInAPackage("..api..")
		.because("business logic must not know about HTTP requests and responses");

	/** Each top-level package under com.mintwise.money (identity, goals, config, dev, ...) is one slice. */
	@ArchTest
	static final ArchRule featuresHaveNoCycles = slices().matching("com.mintwise.money.(*)..")
		.should()
		.beFreeOfCycles()
		.because("features that depend on each other in a circle can't be understood or changed alone");

	@ArchTest
	static final ArchRule calculatorsArePlainJava = noClasses().that()
		.belongToAnyOf(GoalPlanCalculator.class, SpendingSummaryCalculator.class, DedupHasher.class)
		.should()
		.dependOnClassesThat()
		.resideInAnyPackage("org.springframework..", "jakarta.persistence..", "org.hibernate..")
		.because("pure calculators are exact, fast to test and easy to explain without Spring or a database");

	/** Covers @Autowired, @Inject, @Resource and @Value on fields. */
	@ArchTest
	static final ArchRule noFieldInjection = GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION
		.because("constructor injection makes dependencies visible and classes easy to build in tests");

	/**
	 * The one exception is {@code ..dev..}: tools that exist only in the dev profile (the dev
	 * token endpoint, the synthetic-data seeder). They belong to no feature, and keeping them in
	 * one package makes it obvious that none of it runs outside dev.
	 */
	@ArchTest
	static final ArchRule controllersLiveInApiPackages = classes().that()
		.areAnnotatedWith(RestController.class)
		.or()
		.areAnnotatedWith(Controller.class)
		.should()
		.resideInAnyPackage("..api..", "..dev..")
		.because("controllers belong in a feature's api layer, or in dev for dev-only tools");

	@ArchTest
	static final ArchRule commonDoesNotDependOnServices = noClasses().that()
		.resideInAPackage("com.mintwise.common..")
		.should()
		.dependOnClassesThat()
		.resideInAPackage("com.mintwise.money..")
		.because("shared libraries hold technical plumbing that any service can use");

}
