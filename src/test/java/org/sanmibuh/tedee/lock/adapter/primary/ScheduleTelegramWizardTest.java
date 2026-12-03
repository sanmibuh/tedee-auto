package org.sanmibuh.tedee.lock.adapter.primary;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.sanmibuh.tedee.NotificationTestSupport.SPANISH;
import static org.sanmibuh.tedee.NotificationTestSupport.applicationLocale;
import static org.sanmibuh.tedee.NotificationTestSupport.messages;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.port.QueryBus;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.InlineButton;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.AwaitInput;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Execute;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Menu;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Reply;
import org.sanmibuh.tedee.lock.application.AddLockCronExpressionCommand;
import org.sanmibuh.tedee.lock.application.GetAllLocksQuery;
import org.sanmibuh.tedee.lock.application.GetLockQuery;
import org.sanmibuh.tedee.lock.application.RemoveLockCronExpressionCommand;
import org.sanmibuh.tedee.lock.application.UpdateLockCronExpressionCommand;
import org.sanmibuh.tedee.lock.projection.LockProjection;

@ExtendWith({MockitoExtension.class, SoftAssertionsExtension.class})
class ScheduleTelegramWizardTest {

  @Mock private QueryBus queryBus;

  @InjectSoftAssertions private BDDSoftAssertions softly;

  private ScheduleTelegramWizard sut;

  @BeforeEach
  void setUp() {
    sut = new ScheduleTelegramWizard(queryBus, messages(), applicationLocale(Locale.ENGLISH));
  }

  @Nested
  class HandlingCommands {

    @Test
    void should_returnEmpty_whenCommandIsNotSchedule() {
      final var outcome = sut.onCommand("/other");

      then(outcome).isEmpty();
      verifyNoInteractions(queryBus);
    }

    @Test
    void should_returnLockMenu_whenPairedLocksExist() {
      given(queryBus.dispatch(new GetAllLocksQuery()))
          .willReturn(
              List.of(
                  new LockProjection(10, "Front door", List.of()),
                  new LockProjection(20, "Back door", List.of("0 0 22 * * *"))));

      final var outcome = sut.onCommand("/schedule");

      then(outcome)
          .contains(
              new Menu(
                  "Select a lock:",
                  List.of(
                      List.of(new InlineButton("Front door", "lock:10")),
                      List.of(new InlineButton("Back door", "lock:20")))));
    }

    @Test
    void should_returnEmptyLocksReply_whenNoLocksArePaired() {
      given(queryBus.dispatch(new GetAllLocksQuery())).willReturn(List.of());

      final var outcome = sut.onCommand("/schedule");

      then(outcome).contains(new Reply("No paired locks found."));
    }
  }

  @Nested
  class HandlingCallbacks {

    @Test
    void should_returnCronMenuWithIndexedCallbacksAndAddButton_whenLockIsSelected() {
      given(queryBus.dispatch(new GetLockQuery(10)))
          .willReturn(
              new LockProjection(10, "Front door", List.of("0 0 22 * * *", "0 30 23 * * *")));

      final var outcome = sut.onCallback("lock:10");

      then(outcome)
          .contains(
              new Menu(
                  "Schedules for Front door:",
                  List.of(
                      List.of(new InlineButton("0 0 22 * * *", "cron:10:0")),
                      List.of(new InlineButton("0 30 23 * * *", "cron:10:1")),
                      List.of(new InlineButton("➕ Add", "add:10")))));
    }

    @Test
    void should_returnEditAndDeleteMenu_whenCronExpressionIsSelected() {
      given(queryBus.dispatch(new GetLockQuery(10)))
          .willReturn(
              new LockProjection(10, "Front door", List.of("0 0 22 * * *", "0 30 23 * * *")));

      final var outcome = sut.onCallback("cron:10:0");

      then(outcome)
          .contains(
              new Menu(
                  "Cron expression 0 0 22 * * *:",
                  List.of(
                      List.of(
                          new InlineButton("✏️ Edit", "edit:10:0"),
                          new InlineButton("🗑️ Delete", "del:10:0")))));
    }

    @Test
    void should_returnExecuteRemoveCommand_whenDeleteIsSelected() {
      given(queryBus.dispatch(new GetLockQuery(10)))
          .willReturn(
              new LockProjection(10, "Front door", List.of("0 0 22 * * *", "0 30 23 * * *")));

      final var outcome = sut.onCallback("del:10:0");

      then(outcome)
          .contains(
              new Execute(
                  new RemoveLockCronExpressionCommand(10, "0 0 22 * * *"),
                  "Cron expression 0 0 22 * * * deleted."));
    }

    @Test
    void should_returnAwaitInputWithAddCommandBuilder_whenAddIsSelected() {
      final var outcome = sut.onCallback("add:10");

      then(outcome).isPresent().get().isInstanceOf(AwaitInput.class);
      final var awaitInput = (AwaitInput) outcome.orElseThrow();
      softly.then(awaitInput.promptText()).isEqualTo("Send the cron expression:");
      softly
          .then(awaitInput.commandBuilder().apply("0 0 22 * * *"))
          .isEqualTo(new AddLockCronExpressionCommand(10, "0 0 22 * * *"));
      softly
          .then(awaitInput.confirmationText().apply("0 0 22 * * *"))
          .isEqualTo("Cron expression 0 0 22 * * * added.");
      softly
          .then(awaitInput.invalidText().apply("invalid"))
          .isEqualTo("Invalid cron expression: invalid");
    }

    @Test
    void should_returnAwaitInputWithUpdateCommandBuilder_whenEditIsSelected() {
      given(queryBus.dispatch(new GetLockQuery(10)))
          .willReturn(
              new LockProjection(10, "Front door", List.of("0 0 22 * * *", "0 30 23 * * *")));

      final var outcome = sut.onCallback("edit:10:0");

      then(outcome).isPresent().get().isInstanceOf(AwaitInput.class);
      final var awaitInput = (AwaitInput) outcome.orElseThrow();
      softly.then(awaitInput.promptText()).isEqualTo("Send the cron expression:");
      softly
          .then(awaitInput.commandBuilder().apply("0 30 23 * * *"))
          .isEqualTo(new UpdateLockCronExpressionCommand(10, "0 0 22 * * *", "0 30 23 * * *"));
      softly
          .then(awaitInput.confirmationText().apply("0 30 23 * * *"))
          .isEqualTo("Cron expression updated to 0 30 23 * * *.");
      softly
          .then(awaitInput.invalidText().apply("invalid"))
          .isEqualTo("Invalid cron expression: invalid");
    }

    @Test
    void should_returnEmpty_whenCallbackPrefixIsUnknown() {
      then(sut.onCallback("unknown:10")).isEmpty();
    }
  }

  @Nested
  class Localization {

    static Stream<Locale> locales() {
      return Stream.of(Locale.ENGLISH, SPANISH);
    }

    @ParameterizedTest
    @MethodSource("locales")
    void should_defineAllScheduleMessages_whenLoadingLocalizedCatalog(final Locale locale) {
      final var catalog = messages();
      final var codes =
          List.of(
              "schedule.locks.select",
              "schedule.locks.empty",
              "schedule.lock.schedules",
              "schedule.action.add",
              "schedule.cron.select",
              "schedule.action.edit",
              "schedule.action.delete",
              "schedule.cron.deleted",
              "schedule.cron.prompt",
              "schedule.cron.added",
              "schedule.cron.updated",
              "schedule.cron.invalid");

      for (final var code : codes) {
        then(catalog.getMessage(code, new Object[] {"arg"}, locale)).isNotBlank();
      }
    }
  }
}
