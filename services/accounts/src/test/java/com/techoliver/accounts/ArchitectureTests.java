package com.techoliver.accounts;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "com.techoliver.accounts", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTests {

    @ArchTest
    static final ArchRule domainIsPureJava = classes().that().resideInAPackage("..accounts.domain..")
            .should().onlyDependOnClassesThat().resideInAnyPackage("java..", "..accounts.domain..");

    @ArchTest
    static final ArchRule applicationOnlyKnowsTheDomain = classes().that().resideInAPackage("..accounts.application..")
            .should().onlyDependOnClassesThat()
            .resideInAnyPackage("java..", "..accounts.domain..", "..accounts.application..");

    @ArchTest
    static final ArchRule inboundAdaptersDoNotUseOutboundOnes = noClasses().that().resideInAPackage("..adapters.in..")
            .should().dependOnClassesThat().resideInAPackage("..adapters.out..");

    @ArchTest
    static final ArchRule outboundAdaptersDoNotUseInboundOnes = noClasses().that().resideInAPackage("..adapters.out..")
            .should().dependOnClassesThat().resideInAPackage("..adapters.in..");
}
