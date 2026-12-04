package org.sanmibuh.tedee.lock.adapter.primary;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.QueryBus;
import org.sanmibuh.framework.bot.telegram.TelegramBotGateway.InlineButton;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.AwaitInput;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.CallbackOutcome;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.CommandOutcome;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Execute;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Menu;
import org.sanmibuh.framework.bot.telegram.TelegramBotOutcome.Reply;
import org.sanmibuh.framework.bot.telegram.TelegramWizard;
import org.sanmibuh.tedee.ApplicationLocale;
import org.sanmibuh.tedee.lock.application.AddLockCronExpressionCommand;
import org.sanmibuh.tedee.lock.application.GetAllLocksQuery;
import org.sanmibuh.tedee.lock.application.GetLockQuery;
import org.sanmibuh.tedee.lock.application.RemoveLockCronExpressionCommand;
import org.sanmibuh.tedee.lock.application.UpdateLockCronExpressionCommand;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
final class ScheduleTelegramWizard implements TelegramWizard {

  private static final String COMMAND = "/schedule";
  private static final String LOCK_PREFIX = "lock:";
  private static final String CRON_PREFIX = "cron:";
  private static final String ADD_PREFIX = "add:";
  private static final String EDIT_PREFIX = "edit:";
  private static final String DELETE_PREFIX = "del:";
  private static final String SEPARATOR = ":";
  private static final int PARTS = 2;

  private final QueryBus queryBus;
  private final MessageSource messages;
  private final ApplicationLocale applicationLocale;
  private final Map<String, String> knownCrons = new ConcurrentHashMap<>();

  @Override
  public Optional<CommandOutcome> onCommand(final String text) {
    if (!COMMAND.equals(text)) {
      return Optional.empty();
    }
    return Optional.of(start());
  }

  @Override
  public Optional<CallbackOutcome> onCallback(final String data) {
    return Step.from(data).map(step -> step.apply(data.substring(step.prefix.length()), this));
  }

  private CommandOutcome start() {
    final var locks = queryBus.dispatch(new GetAllLocksQuery());
    if (locks.isEmpty()) {
      return new Reply(localized("schedule.locks.empty"));
    }
    final var buttons =
        locks.stream()
            .map(lock -> List.of(new InlineButton(lock.name(), LOCK_PREFIX + lock.id())))
            .toList();
    return new Menu(localized("schedule.locks.select"), buttons);
  }

  private String registerCron(final String cron) {
    final var key = cronKey(cron);
    knownCrons.put(key, cron);
    return key;
  }

  private CronTarget parseTarget(final String payload) {
    final var parts = payload.split(SEPARATOR, PARTS);
    final var lockId = Integer.parseInt(parts[0]);
    final var cron = knownCrons.getOrDefault(parts[1], parts[1]);
    return new CronTarget(lockId, cron);
  }

  static String cronKey(final String cron) {
    return Integer.toHexString(cron.hashCode());
  }

  private String localized(final String code, final Object... args) {
    return messages.getMessage(code, args, applicationLocale.current());
  }

  @RequiredArgsConstructor
  private enum Step {
    SELECT_LOCK(LOCK_PREFIX) {
      @Override
      CallbackOutcome apply(final String payload, final ScheduleTelegramWizard wizard) {
        final var lock = wizard.queryBus.dispatch(new GetLockQuery(Integer.parseInt(payload)));
        final var cronButtons =
            lock.cronExpressions().stream()
                .map(cron ->
                    List.of(
                        new InlineButton(
                            cron,
                            CRON_PREFIX + lock.id() + SEPARATOR + wizard.registerCron(cron))));
        final var addButton =
            Stream.of(
                List.of(
                    new InlineButton(
                        wizard.localized("schedule.action.add"), ADD_PREFIX + lock.id())));
        return new Menu(
            wizard.localized("schedule.lock.schedules", lock.name()),
            Stream.concat(cronButtons, addButton).toList());
      }
    },
    SELECT_CRON(CRON_PREFIX) {
      @Override
      CallbackOutcome apply(final String payload, final ScheduleTelegramWizard wizard) {
        final var target = wizard.parseTarget(payload);
        return new Menu(
            wizard.localized("schedule.cron.select", target.cron()),
            List.of(
                List.of(
                    new InlineButton(
                        wizard.localized("schedule.action.edit"), EDIT_PREFIX + payload),
                    new InlineButton(
                        wizard.localized("schedule.action.delete"), DELETE_PREFIX + payload))));
      }
    },
    DELETE_CRON(DELETE_PREFIX) {
      @Override
      CallbackOutcome apply(final String payload, final ScheduleTelegramWizard wizard) {
        final var target = wizard.parseTarget(payload);
        return new Execute(
            new RemoveLockCronExpressionCommand(target.lockId(), target.cron()),
            wizard.localized("schedule.cron.deleted", target.cron()));
      }
    },
    ADD_CRON(ADD_PREFIX) {
      @Override
      CallbackOutcome apply(final String payload, final ScheduleTelegramWizard wizard) {
        final var lockId = Integer.parseInt(payload);
        return new AwaitInput(
            wizard.localized("schedule.cron.prompt"),
            cron -> new AddLockCronExpressionCommand(lockId, cron),
            cron -> wizard.localized("schedule.cron.added", cron));
      }
    },
    EDIT_CRON(EDIT_PREFIX) {
      @Override
      CallbackOutcome apply(final String payload, final ScheduleTelegramWizard wizard) {
        final var target = wizard.parseTarget(payload);
        return new AwaitInput(
            wizard.localized("schedule.cron.prompt"),
            newCron -> new UpdateLockCronExpressionCommand(target.lockId(), target.cron(), newCron),
            newCron -> wizard.localized("schedule.cron.updated", newCron));
      }
    };

    private final String prefix;

    static Optional<Step> from(final String data) {
      return Arrays.stream(values()).filter(step -> data.startsWith(step.prefix)).findFirst();
    }

    abstract CallbackOutcome apply(String payload, ScheduleTelegramWizard wizard);
  }

  private record CronTarget(int lockId, String cron) {}
}
