package com.mintwise.assistant;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.mintwise.assistant.evaluation.domain.GateSweep;
import com.mintwise.assistant.evaluation.domain.KeyFacts;
import com.mintwise.assistant.evaluation.domain.RetrievalMetrics;
import com.mintwise.assistant.evaluation.domain.RetrievalReport;
import com.mintwise.assistant.knowledge.domain.Chunker;
import com.mintwise.assistant.knowledge.domain.ContentHash;
import com.mintwise.assistant.knowledge.domain.TokenEstimator;
import com.mintwise.assistant.retrieval.domain.KeywordQuestion;
import com.mintwise.assistant.retrieval.domain.PromptBudget;
import com.mintwise.assistant.retrieval.domain.ReciprocalRankFusion;
import com.mintwise.assistant.retrieval.domain.RelevanceGate;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.GeneralCodingRules;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RestController;

/**
 * The layer rules of the assistant-service design, copied from money-service's ArchitectureTest and
 * adapted. ArchUnit reads the compiled .class files and checks "class A uses class B" rules.
 * <p>
 * Production code only. {@code com.mintwise} covers assistant-service, mintwise-common and mintwise-llm.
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

	@ArchTest
	static final ArchRule pureClassesArePlainJava = noClasses().that()
		.belongToAnyOf(Chunker.class, ContentHash.class, KeyFacts.class, TokenEstimator.class, KeywordQuestion.class,
				ReciprocalRankFusion.class, RelevanceGate.class, PromptBudget.class, RetrievalMetrics.class,
				GateSweep.class, RetrievalReport.class)
		.should()
		.dependOnClassesThat()
		.resideInAnyPackage("org.springframework..", "org.apache.pdfbox..", "org.jsoup..", "..infra..")
		.because("pure classes are fast to test and easy to explain without Spring or files");

	/** Each top-level package under com.mintwise.assistant (knowledge, retrieval, config, dev, ...) is one slice. */
	@ArchTest
	static final ArchRule featuresHaveNoCycles = slices().matching("com.mintwise.assistant.(*)..")
		.should()
		.beFreeOfCycles()
		.because("features that depend on each other in a circle can't be understood or changed alone");

	/** Covers @Autowired, @Inject, @Resource and @Value on fields. */
	@ArchTest
	static final ArchRule noFieldInjection = GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION
		.because("constructor injection makes dependencies visible and classes easy to build in tests");

	/** The one exception is {@code ..dev..}: tools that exist only in the dev profile. */
	@ArchTest
	static final ArchRule controllersLiveInApiPackages = classes().that()
		.areAnnotatedWith(RestController.class)
		.or()
		.areAnnotatedWith(Controller.class)
		.should()
		.resideInAnyPackage("..api..", "..dev..")
		.because("controllers belong in a feature's api layer, or in dev for dev-only tools");

	@ArchTest
	static final ArchRule librariesDoNotDependOnServices = noClasses().that()
		.resideInAnyPackage("com.mintwise.common..", "com.mintwise.llm..")
		.should()
		.dependOnClassesThat()
		.resideInAPackage("com.mintwise.assistant..")
		.because("shared libraries hold technical plumbing that any service can use");

	/** The LLD's rule: retrieval and answering only see LlmClient, so swapping Ollama for Bedrock is a profile change. */
	@ArchTest
	static final ArchRule onlyLlmModuleTalksToModelProviders = noClasses().that()
		.resideInAPackage("com.mintwise.assistant..")
		.should()
		.dependOnClassesThat()
		.resideInAnyPackage("org.springframework.ai..")
		.because("the service talks to models only through mintwise-llm's LlmClient interface");

}
