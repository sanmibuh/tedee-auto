package org.sanmibuh.tedee.automation;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.mickaelb.api.AssertHibernateSQLCount;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaMember;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.domain.JavaParameterizedType;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import jakarta.persistence.Entity;
import java.util.Set;
import org.immutables.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.sanmibuh.ddd.domain.AggregateRoot;
import org.sanmibuh.ddd.domain.AggregateRootId;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EntityId;
import org.sanmibuh.ddd.domain.Snapshot;
import org.sanmibuh.ddd.port.Command;
import org.sanmibuh.ddd.port.CommandHandler;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.ddd.port.Query;
import org.sanmibuh.ddd.port.QueryHandler;
import org.sanmibuh.framework.observability.MonitoredIntegration;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.springframework.dao.OptimisticLockingFailureException;

@AnalyzeClasses(packages = "org.sanmibuh")
class HexagonalArchitectureTest {

  @ArchTest
  static final ArchRule should_forbidApplicationDependencies_whenInDomainOrProjectionLayer =
      noClasses()
          .that()
          .resideInAnyPackage("..domain..", "..projection..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("..application..");

  @ArchTest
  static final ArchRule should_forbidDomainDependencies_whenInProjectionLayer =
      noClasses()
          .that()
          .resideInAPackage("..projection..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("..domain..");

  @ArchTest
  static final ArchRule should_forbidAdapterDependencies_whenInApplicationLayer =
      noClasses()
          .that()
          .resideInAPackage("..application..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("..adapter..");

  @ArchTest
  static final ArchRule should_forbidDomainAndSecondaryDependencies_whenInPrimarySlice =
      noClasses()
          .that()
          .resideInAPackage("..adapter.primary..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("org.sanmibuh.tedee..domain..", "..adapter.secondary..");

  @ArchTest
  static final ArchRule should_forbidHandlersAndProjectionRepositories_whenInPrimarySlice =
      noClasses()
          .that()
          .resideInAPackage("..adapter.primary..")
          .should()
          .dependOnClassesThat()
          .areAssignableTo(CommandHandler.class)
          .orShould()
          .dependOnClassesThat()
          .areAssignableTo(QueryHandler.class)
          .orShould()
          .dependOnClassesThat(
              JavaClass.Predicates.resideInAPackage("..projection..")
                  .and(JavaClass.Predicates.simpleNameEndingWith("Repository")));

  @ArchTest
  static final ArchRule should_forbidPrimaryAndApplicationDependencies_whenInSecondarySlice =
      noClasses()
          .that()
          .resideInAPackage("..adapter.secondary..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("..adapter.primary..", "..application..");

  @ArchTest
  static final ArchRule should_forbidSpringDependencies_whenInDomainOrProjectionLayer =
      noClasses()
          .that()
          .resideInAnyPackage("..domain..", "..projection..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("org.springframework..");

  @ArchTest
  static final ArchRule should_beNamedJpaEntityInPersistenceAdapter_whenAnnotatedWithEntity =
      classes()
          .that()
          .resideInAPackage("org.sanmibuh.tedee..")
          .and()
          .areAnnotatedWith(Entity.class)
          .should()
          .haveSimpleNameEndingWith("JpaEntity")
          .andShould()
          .resideInAPackage("..adapter.secondary.persistence..");

  @ArchTest
  static final ArchRule should_resideInSecondaryEventPackage_whenImplementingDomainEventHandler =
      classes()
          .that()
          .implement(DomainEventHandler.class)
          .and()
          .resideInAPackage("org.sanmibuh.tedee..")
          .should()
          .resideInAPackage("..adapter.secondary.event..");

  @ArchTest
  static final ArchRule should_forbidAdapterDependencies_whenInDomainOrProjectionLayer =
      noClasses()
          .that()
          .resideInAnyPackage("..domain..", "..projection..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("..adapter..");

  @ArchTest
  static final ArchRule should_carryOnlyScalarOrEventPayloadRecords_whenDomainEvent =
      classes().that().implement(DomainEvent.class).should(haveOnlyAllowedPayloadFields());

  @ArchTest
  static final ArchRule should_implementExactlyOneEventMarker_whenDomainEvent =
      classes()
          .that()
          .resideInAPackage("org.sanmibuh.tedee..")
          .and()
          .implement(DomainEvent.class)
          .and()
          .areNotInterfaces()
          .should(implementExactlyOneEventMarker());

  @ArchTest
  static final ArchRule should_carryOnlyScalarOrImmutableListPayloads_whenSnapshot =
      classes().that().implement(Snapshot.class).should(haveOnlyAllowedSnapshotFields());

  @ArchTest
  static final ArchRule should_beRecord_whenSnapshot =
      classes().that().implement(Snapshot.class).should().beRecords();

  @ArchTest
  static final ArchRule should_beFinal_whenConcreteAggregate =
      classes()
          .that()
          .areAssignableTo(AggregateRoot.class)
          .and()
          .doNotHaveModifier(JavaModifier.ABSTRACT)
          .should()
          .haveModifier(JavaModifier.FINAL);

  @ArchTest
  static final ArchRule should_resideInEventPackage_whenLockDomainEvent =
      classes()
          .that()
          .resideInAPackage("org.sanmibuh.tedee.lock.domain..")
          .and()
          .implement(DomainEvent.class)
          .should()
          .resideInAPackage("..domain.event..");

  @ArchTest
  static final ArchRule should_resideInExceptionPackage_whenLockDomainException =
      classes()
          .that()
          .resideInAPackage("org.sanmibuh.tedee.lock.domain..")
          .and()
          .areAssignableTo(RuntimeException.class)
          .should()
          .resideInAPackage("..domain.exception..");

  @ArchTest
  static final ArchRule should_resideInValueObjectPackage_whenLockDomainEnum =
      classes()
          .that()
          .resideInAPackage("org.sanmibuh.tedee.lock.domain..")
          .and()
          .areEnums()
          .should()
          .resideInAPackage("..domain.vo..");

  @ArchTest
  static final ArchRule should_resideInValueObjectPackage_whenLockAggregateRootId =
      classes()
          .that()
          .resideInAPackage("org.sanmibuh.tedee.lock.domain..")
          .and()
          .implement(AggregateRootId.class)
          .should()
          .resideInAPackage("..domain.vo..");

  @ArchTest
  static final ArchRule should_resideInValueObjectPackage_whenLockJpaEntityId =
      classes()
          .that()
          .resideInAPackage("org.sanmibuh.tedee.lock.domain..")
          .and()
          .implement(EntityId.class)
          .should()
          .resideInAPackage("..domain.vo..");

  @ArchTest
  static final ArchRule should_forbidDomainDependencies_whenCommandOrQuery =
      noClasses()
          .that()
          .implement(Command.class)
          .or()
          .implement(Query.class)
          .should()
          .dependOnClassesThat()
          .resideInAPackage("..domain..");

  @ArchTest
  static final ArchRule should_resideInViewSubpackageWithMatchingRepository_whenInProjectionLayer =
      classes()
          .that()
          .resideInAPackage("..projection..")
          .and()
          .areTopLevelClasses()
          .should()
          .resideInAPackage("..projection.(*)")
          .andShould(beProjectionOrMatchingProjectionRepository());

  @ArchTest
  static final ArchRule should_populateAllAttributes_whenBuildingImmutableInProductionCode =
      methods()
          .that()
          .areDeclaredInClassesThat(resideInProductionCode())
          .should(populateAllImmutableAttributesWhenBuilding());

  @ArchTest
  static final ArchRule should_assertHibernateSqlCount_whenRepositoryTest =
      methods()
          .that()
          .areAnnotatedWith(Test.class)
          .or()
          .areAnnotatedWith(ParameterizedTest.class)
          .and()
          .areDeclaredInClassesThat(belongToRepositoryTest())
          .should(assertSqlCountOrExpectOptimisticLockFailure());

  @ArchTest
  static final ArchRule
      should_haveUniqueMethodNamesPerIntegration_whenAnnotatedWithMonitoredIntegration =
          classes()
              .that(resideInProductionCode())
              .and()
              .areAnnotatedWith(MonitoredIntegration.class)
              .should(haveUniqueMethodNamesPerIntegration());

  @ArchTest
  static final ArchRule should_forbidTedeeDependencies_whenInDddOrFrameworkPackage =
      noClasses()
          .that(resideInProductionCode())
          .and()
          .resideInAnyPackage("org.sanmibuh.ddd..", "org.sanmibuh.framework..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("org.sanmibuh.tedee..");

  private static final Set<String> ALLOWED_SCALAR_PACKAGES = Set.of("java.time", "java.math");
  private static final Set<String> ALLOWED_SCALAR_TYPES =
      Set.of(
          "java.lang.String",
          "java.lang.Boolean",
          "java.lang.Byte",
          "java.lang.Short",
          "java.lang.Integer",
          "java.lang.Long",
          "java.lang.Float",
          "java.lang.Double",
          "java.lang.Character",
          "java.net.URI",
          "java.util.UUID");

  private static ArchCondition<JavaClass> haveUniqueMethodNamesPerIntegration() {
    return new ArchCondition<>("have unique method names per monitored integration") {
      private java.util.Collection<JavaClass> monitoredTypes = java.util.List.of();

      @Override
      public void init(final java.util.Collection<JavaClass> allObjectsToTest) {
        monitoredTypes = allObjectsToTest;
      }

      @Override
      public void check(final JavaClass javaClass, final ConditionEvents events) {
        final var integration = javaClass.getAnnotationOfType(MonitoredIntegration.class).value();
        final var methodNames =
            javaClass.getMethods().stream()
                .map(com.tngtech.archunit.core.domain.JavaMember::getName)
                .collect(java.util.stream.Collectors.toSet());
        monitoredTypes.stream()
            .filter(other -> !other.equals(javaClass))
            .filter(other ->
                other.getAnnotationOfType(MonitoredIntegration.class).value().equals(integration))
            .forEach(other ->
                other.getMethods().stream()
                    .map(com.tngtech.archunit.core.domain.JavaMember::getName)
                    .filter(methodNames::contains)
                    .distinct()
                    .forEach(collidingName ->
                        events.add(
                            SimpleConditionEvent.violated(
                                javaClass,
                                "%s and %s both declare operation '%s' for integration '%s'"
                                    .formatted(
                                        javaClass.getName(),
                                        other.getName(),
                                        collidingName,
                                        integration)))));
      }
    };
  }

  private static ArchCondition<JavaClass> beProjectionOrMatchingProjectionRepository() {
    return new ArchCondition<>(
        "be a <Name>Projection record/@Value.Immutable interface or its <Name>ProjectionRepository") {
      @Override
      public void check(final JavaClass javaClass, final ConditionEvents events) {
        if (javaClass.getSimpleName().startsWith("Immutable")
            && javaClass.getSimpleName().endsWith("Projection")) {
          return;
        }
        if (javaClass.getSimpleName().endsWith("Projection")
            && (javaClass.isRecord()
                || (javaClass.isInterface() && javaClass.isAnnotatedWith(Value.Immutable.class)))) {
          final var repositorySimpleName = javaClass.getSimpleName() + "Repository";
          if (!hasClassInSamePackage(javaClass, repositorySimpleName)) {
            events.add(
                SimpleConditionEvent.violated(
                    javaClass,
                    "%s is missing its companion %s.%s"
                        .formatted(
                            javaClass.getName(),
                            javaClass.getPackageName(),
                            repositorySimpleName)));
          }
          return;
        }
        if (javaClass.getSimpleName().endsWith("ProjectionRepository") && javaClass.isInterface()) {
          final var projectionSimpleName =
              javaClass
                  .getSimpleName()
                  .substring(0, javaClass.getSimpleName().length() - "Repository".length());
          if (!hasClassInSamePackage(javaClass, projectionSimpleName)) {
            events.add(
                SimpleConditionEvent.violated(
                    javaClass,
                    "%s has no matching %s.%s"
                        .formatted(
                            javaClass.getName(),
                            javaClass.getPackageName(),
                            projectionSimpleName)));
          }
          return;
        }
        events.add(
            SimpleConditionEvent.violated(
                javaClass,
                "%s in projection package must be a <Name>Projection record/@Value.Immutable interface or <Name>ProjectionRepository interface"
                    .formatted(javaClass.getName())));
      }
    };
  }

  private static boolean hasClassInSamePackage(final JavaClass javaClass, final String simpleName) {
    return javaClass.getPackage().getClasses().stream()
        .anyMatch(candidate -> candidate.getSimpleName().equals(simpleName));
  }

  private static DescribedPredicate<JavaClass> resideInProductionCode() {
    return new DescribedPredicate<>("reside in hand-written production code") {
      @Override
      public boolean test(final JavaClass javaClass) {
        return !javaClass.getSimpleName().startsWith("Immutable")
            && javaClass
                .getSource()
                .map(source -> !source.getUri().toString().contains("/test-classes/"))
                .orElse(false);
      }
    };
  }

  private static ArchCondition<com.tngtech.archunit.core.domain.JavaMethod>
      populateAllImmutableAttributesWhenBuilding() {
    return new ArchCondition<>("populate all attributes when calling Immutable*.Builder.build()") {
      @Override
      public void check(
          final com.tngtech.archunit.core.domain.JavaMethod method, final ConditionEvents events) {
        final var calledTargetsByOwner =
            method.getMethodCallsFromSelf().stream()
                .collect(
                    java.util.stream.Collectors.groupingBy(
                        JavaAccess::getTargetOwner,
                        java.util.stream.Collectors.mapping(
                            call -> call.getTarget().getName(),
                            java.util.stream.Collectors.toSet())));
        calledTargetsByOwner.forEach((owner, calledMethodNames) -> {
          if (!calledMethodNames.contains("build") || !owner.getSimpleName().equals("Builder")) {
            return;
          }
          owner
              .getEnclosingClass()
              .filter(enclosing -> enclosing.getSimpleName().startsWith("Immutable"))
              .flatMap(enclosing ->
                  enclosing.getRawInterfaces().stream()
                      .filter(iface -> iface.isAnnotatedWith(Value.Immutable.class))
                      .findFirst())
              .ifPresent(immutableType ->
                  immutableType.getMethods().stream()
                      .filter(attr ->
                          !attr.getModifiers().contains(JavaModifier.STATIC)
                              && attr.getRawParameterTypes().isEmpty())
                      .map(JavaMember::getName)
                      .filter(attrName -> !calledMethodNames.contains(attrName))
                      .forEach(missingAttr ->
                          events.add(
                              SimpleConditionEvent.violated(
                                  method,
                                  "%s builds %s without setting attribute '%s'"
                                      .formatted(
                                          method.getFullName(),
                                          immutableType.getSimpleName(),
                                          missingAttr)))));
        });
      }
    };
  }

  private static DescribedPredicate<JavaClass> belongToRepositoryTest() {
    return new DescribedPredicate<>("belong to a @RepositoryTest class") {
      @Override
      public boolean test(final JavaClass javaClass) {
        return javaClass.isAnnotatedWith(RepositoryTest.class)
            || javaClass.getEnclosingClass().map(this::test).orElse(false);
      }
    };
  }

  private static ArchCondition<com.tngtech.archunit.core.domain.JavaMethod>
      assertSqlCountOrExpectOptimisticLockFailure() {
    return new ArchCondition<>(
        "be annotated with @AssertHibernateSQLCount unless expecting OptimisticLockingFailureException") {
      @Override
      public void check(
          final com.tngtech.archunit.core.domain.JavaMethod method, final ConditionEvents events) {
        final boolean hasSqlCount = method.isAnnotatedWith(AssertHibernateSQLCount.class);
        final boolean expectsOptimisticLock =
            method.getReferencedClassObjects().stream()
                .anyMatch(
                    ref -> ref.getValue().isEquivalentTo(OptimisticLockingFailureException.class));
        if (!hasSqlCount && !expectsOptimisticLock) {
          events.add(
              SimpleConditionEvent.violated(
                  method,
                  "%s in @RepositoryTest must be annotated with @AssertHibernateSQLCount"
                      .formatted(method.getFullName())));
        }
      }
    };
  }

  private static ArchCondition<JavaClass> implementExactlyOneEventMarker() {
    return new ArchCondition<>("implement exactly one aggregate event marker") {
      @Override
      public void check(final JavaClass event, final ConditionEvents events) {
        final var markers =
            event.getRawInterfaces().stream()
                .filter(marker -> !marker.isEquivalentTo(DomainEvent.class))
                .filter(marker -> marker.isAssignableTo(DomainEvent.class))
                .toList();
        if (markers.size() != 1) {
          events.add(
              SimpleConditionEvent.violated(
                  event,
                  "%s must implement exactly one aggregate event marker but implements %d: %s"
                      .formatted(event.getName(), markers.size(), markers)));
        }
      }
    };
  }

  private static ArchCondition<JavaClass> haveOnlyAllowedPayloadFields() {
    return new ArchCondition<>("carry only scalar or event-owned record payloads") {
      @Override
      public void check(final JavaClass event, final ConditionEvents events) {
        event.getFields().stream()
            .filter(field -> !field.getModifiers().contains(JavaModifier.STATIC))
            .filter(field -> !isAllowedPayload(field.getRawType(), event))
            .forEach(field ->
                events.add(
                    SimpleConditionEvent.violated(
                        field,
                        "%s has unsupported payload field %s of type %s"
                            .formatted(
                                event.getName(), field.getName(), field.getRawType().getName()))));
      }
    };
  }

  private static boolean isScalar(final JavaClass type) {
    return type.isPrimitive()
        || type.isEnum()
        || ALLOWED_SCALAR_TYPES.contains(type.getName())
        || ALLOWED_SCALAR_PACKAGES.contains(type.getPackageName());
  }

  private static boolean isAllowedPayload(final JavaClass type, final JavaClass event) {
    return isEventMetadata(type)
        || isScalar(type)
        || (type.isRecord()
            && type.getName().startsWith(event.getName() + "$")
            && type.getFields().stream()
                .filter(field -> !field.getModifiers().contains(JavaModifier.STATIC))
                .allMatch(field -> isScalar(field.getRawType())));
  }

  private static boolean isEventMetadata(final JavaClass type) {
    return "org.sanmibuh.ddd.domain.EventMetadata".equals(type.getName());
  }

  private static ArchCondition<JavaClass> haveOnlyAllowedSnapshotFields() {
    return new ArchCondition<>("carry only scalar or immutable list payloads") {
      @Override
      public void check(final JavaClass snapshot, final ConditionEvents events) {
        snapshot.getFields().stream()
            .filter(field -> !field.getModifiers().contains(JavaModifier.STATIC))
            .filter(field -> !isAllowedSnapshotField(field))
            .forEach(field ->
                events.add(
                    SimpleConditionEvent.violated(
                        field,
                        "%s has unsupported snapshot field %s of type %s"
                            .formatted(
                                snapshot.getName(),
                                field.getName(),
                                field.getRawType().getName()))));
      }
    };
  }

  private static boolean isAllowedSnapshotField(final JavaField field) {
    final var type = field.getRawType();
    return isScalar(type)
        || (type.isAssignableTo(java.util.List.class)
            && field.getType() instanceof JavaParameterizedType parameterizedType
            && parameterizedType.getActualTypeArguments().size() == 1
            && isScalar(parameterizedType.getActualTypeArguments().getFirst().toErasure()));
  }
}
