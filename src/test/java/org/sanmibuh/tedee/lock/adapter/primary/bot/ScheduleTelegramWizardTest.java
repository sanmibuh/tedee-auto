package org.sanmibuh.tedee.lock.adapter.primary.bot;

import static org.assertj.core.api.BDDAssertions.then;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.sanmibuh.tedee.NotificationTestSupport.SPANISH;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;
import static org.sanmibuh.tedee.lock.adapter.primary.bot.ScheduleTelegramWizard.cronKey;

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
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.AwaitInput;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Execute;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Menu;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Reply;
import org.sanmibuh.framework.bot.telegram.TelegramGateway.InlineButton;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.tedee.lock.application.AddLockCronExpressionCommand;
import org.sanmibuh.tedee.lock.application.GetAllLocksQuery;
import org.sanmibuh.tedee.lock.application.GetLockQuery;
import org.sanmibuh.tedee.lock.application.RemoveLockCronExpressionCommand;
import org.sanmibuh.tedee.lock.application.UpdateLockCronExpressionCommand;
import org.sanmibuh.tedee.lock.projection.cron.LockCronProjection;

@ExtendWith({MockitoExtension.class, SoftAssertionsExtension.class})
class ScheduleTelegramWizardTest {

  private static final String CRON_22 = "0 0 22 * * *";
  private static final String CRON_23_30 = "0 30 23 * * *";
  private static final String CRON_22_KEY = cronKey(CRON_22);
  private static final String CRON_23_30_KEY = cronKey(CRON_23_30);

  @Mock private QueryBus queryBus;

  @InjectSoftAssertions private BDDSoftAssertions softly;

  private ScheduleTelegramWizard sut;

  @BeforeEach
  void setUp() {
    sut = new ScheduleTelegramWizard(queryBus, localizedMessages(Locale.ENGLISH));
  }

  @Nested
  class HandlingCommands {

    @Test
    void should_exposeScheduleCommandNameAndLocalizedDescription_whenConfigured() {
      final var messages = mock(LocalizedMessages.class);
      given(messages.get("schedule.command.description")).willReturn("schedule description");
      sut = new ScheduleTelegramWizard(queryBus, messages);

      softly.then(sut.command()).isEqualTo("schedule");
      softly.then(sut.description()).isEqualTo("schedule description");
    }

    @Test
    void should_returnLockMenu_whenPairedLocksExist() {
      given(queryBus.dispatch(new GetAllLocksQuery()))
          .willReturn(
              List.of(
                  new LockCronProjection(10, "Front door", List.of()),
                  new LockCronProjection(20, "Back door", List.of(CRON_22))));

      final var outcome = sut.onCommand();

      then(outcome)
          .isEqualTo(
              new Menu(
                  "Select a lock:",
                  List.of(
                      List.of(new InlineButton("Front door", "lock:10")),
                      List.of(new InlineButton("Back door", "lock:20")))));
    }

    @Test
    void should_returnEmptyLocksReply_whenNoLocksArePaired() {
      given(queryBus.dispatch(new GetAllLocksQuery())).willReturn(List.of());

      final var outcome = sut.onCommand();

      then(outcome).isEqualTo(new Reply("No paired locks found."));
    }
  }

  @Nested
  class HandlingCallbacks {

    @Test
    void should_returnCronMenuWithAddButton_whenLockIsSelected() {
      given(queryBus.dispatch(new GetLockQuery(10)))
          .willReturn(new LockCronProjection(10, "Front door", List.of(CRON_22, CRON_23_30)));

      final var outcome = sut.onCallback("lock:10");

      then(outcome)
          .contains(
              new Menu(
                  "Schedules for Front door:",
                  List.of(
                      List.of(new InlineButton(CRON_22, "cron:10:" + CRON_22_KEY)),
                      List.of(new InlineButton(CRON_23_30, "cron:10:" + CRON_23_30_KEY)),
                      List.of(new InlineButton("➕ Add", "add:10")))));
    }

    @Test
    void should_returnEditAndDeleteMenu_whenCronExpressionIsSelected() {
      given(queryBus.dispatch(new GetLockQuery(10)))
          .willReturn(new LockCronProjection(10, "Front door", List.of(CRON_22, CRON_23_30)));
      sut.onCallback("lock:10");

      final var outcome = sut.onCallback("cron:10:" + CRON_22_KEY);

      then(outcome)
          .contains(
              new Menu(
                  "Cron expression 0 0 22 * * *:",
                  List.of(
                      List.of(
                          new InlineButton("✏️ Edit", "edit:10:" + CRON_22_KEY),
                          new InlineButton("🗑️ Delete", "del:10:" + CRON_22_KEY)))));
    }

    @Test
    void should_returnExecuteRemoveCommand_whenDeleteIsSelected() {
      given(queryBus.dispatch(new GetLockQuery(10)))
          .willReturn(new LockCronProjection(10, "Front door", List.of(CRON_22, CRON_23_30)));
      sut.onCallback("lock:10");
      clearInvocations(queryBus);

      final var outcome = sut.onCallback("del:10:" + CRON_22_KEY);

      verifyNoInteractions(queryBus);
      then(outcome)
          .contains(
              new Execute(
                  new RemoveLockCronExpressionCommand(10, CRON_22),
                  "Cron expression 0 0 22 * * * deleted."));
    }

    @Test
    void should_resolveCronFromPersistedSchedules_whenCallbackArrivesAfterRestart() {
      given(queryBus.dispatch(new GetLockQuery(10)))
          .willReturn(new LockCronProjection(10, "Front door", List.of(CRON_22, CRON_23_30)));

      final var outcome = sut.onCallback("del:10:" + CRON_22_KEY);

      then(outcome)
          .contains(
              new Execute(
                  new RemoveLockCronExpressionCommand(10, CRON_22),
                  "Cron expression 0 0 22 * * * deleted."));
    }

    @Test
    void should_produceDistinctKeys_whenCronExpressionsShareJavaHashCode() {
      then(cronKey("0 54 15 6 11 *")).isNotEqualTo(cronKey("0 27 8 2 6 *"));
    }

    @Test
    void should_returnAwaitInputWithAddCommandBuilder_whenAddIsSelected() {
      final var outcome = sut.onCallback("add:10");

      then(outcome).isPresent().get().isInstanceOf(AwaitInput.class);
      final var awaitInput = (AwaitInput) outcome.orElseThrow();
      softly.then(awaitInput.promptText()).isEqualTo("Send the cron expression:");
      softly
          .then(awaitInput.commandBuilder().apply(CRON_22))
          .isEqualTo(new AddLockCronExpressionCommand(10, CRON_22));
      softly
          .then(awaitInput.confirmationText().apply(CRON_22))
          .isEqualTo("Cron expression 0 0 22 * * * added.");
    }

    @Test
    void should_returnAwaitInputWithUpdateCommandBuilder_whenEditIsSelected() {
      given(queryBus.dispatch(new GetLockQuery(10)))
          .willReturn(new LockCronProjection(10, "Front door", List.of(CRON_22, CRON_23_30)));
      sut.onCallback("lock:10");

      final var outcome = sut.onCallback("edit:10:" + CRON_22_KEY);

      then(outcome).isPresent().get().isInstanceOf(AwaitInput.class);
      final var awaitInput = (AwaitInput) outcome.orElseThrow();
      softly.then(awaitInput.promptText()).isEqualTo("Send the cron expression:");
      softly
          .then(awaitInput.commandBuilder().apply(CRON_23_30))
          .isEqualTo(new UpdateLockCronExpressionCommand(10, CRON_22, CRON_23_30));
      softly
          .then(awaitInput.confirmationText().apply(CRON_23_30))
          .isEqualTo("Cron expression updated to 0 30 23 * * *.");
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
      final var catalog = localizedMessages(locale);
      final var codes =
          List.of(
              "schedule.command.description",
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
              "schedule.cron.invalid",
              "schedule.cron.not_found",
              "aggregate.not_found",
              "lock.id.invalid",
              "lock.state.invalid",
              "lock.jam_status.invalid",
              "battery.level.invalid");

      for (final var code : codes) {
        then(catalog.get(code, "arg0", "arg1")).isNotBlank();
      }
    }
  }
}
