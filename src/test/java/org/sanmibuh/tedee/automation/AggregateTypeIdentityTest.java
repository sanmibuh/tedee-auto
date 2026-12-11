package org.sanmibuh.tedee.automation;

import static org.assertj.core.api.BDDAssertions.then;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import org.sanmibuh.ddd.domain.AggregateRoot;

@AnalyzeClasses(
    packages = "org.sanmibuh.tedee",
    importOptions = ImportOption.DoNotIncludeTests.class)
class AggregateTypeIdentityTest {

  @ArchTest
  static void should_preserveAggregateTypeIdentifiers_whenAggregatesAreDeclared(
      final JavaClasses sut) {
    final var aggregateNames =
        sut.stream()
            .filter(javaClass -> javaClass.isAssignableTo(AggregateRoot.class))
            .filter(javaClass -> !javaClass.getModifiers().contains(JavaModifier.ABSTRACT))
            .map(JavaClass::getSimpleName)
            .toList();

    then(aggregateNames).containsExactlyInAnyOrder("Lock", "Bridge");
  }
}
