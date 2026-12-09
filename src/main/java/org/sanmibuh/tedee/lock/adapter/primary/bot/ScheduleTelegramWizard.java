package org.sanmibuh.tedee.lock.adapter.primary.bot;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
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
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.tedee.lock.application.AddLockCronExpressionCommand;
import org.sanmibuh.tedee.lock.application.GetAllLocksQuery;
import org.sanmibuh.tedee.lock.application.GetLockQuery;
import org.sanmibuh.tedee.lock.application.RemoveLockCronExpressionCommand;
import org.sanmibuh.tedee.lock.application.UpdateLockCronExpressionCommand;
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
  private final LocalizedMessages messages;
  private final Map<String, String> knownCrons = new ConcurrentHashMap<>();

  @Override
  public String command() {
    return "";
  }

  @Override
  public String description() {
    return "";
  }

  @Override
  public CommandOutcome onCommand() {
    return start();
  }

  @Override
  public Optional<CallbackOutcome> onCallback(final String data) {
    return Step.from(data).map(step -> step.apply(data.substring(step.prefix.length()), this));
  }

  private CommandOutcome start() {
    final var locks = queryBus.dispatch(new GetAllLocksQuery());
    if (locks.isEmpty()) {
      return new Reply(messages.get("schedule.locks.empty"));
    }
    final var buttons =
        locks.stream()
            .map(lock -> List.of(new InlineButton(lock.name(), LOCK_PREFIX + lock.id())))
            .toList();
    return new Menu(messages.get("schedule.locks.select"), buttons);
  }

  private String registerCron(final String cron) {
    final var key = cronKey(cron);
    knownCrons.put(key, cron);
    return key;
  }

  private CronTarget parseTarget(final String payload) {
    final var parts = payload.split(SEPARATOR, PARTS);
    final var lockId = Integer.parseInt(parts[0]);
    return new CronTarget(lockId, resolveCron(lockId, parts[1]));
  }

  private String resolveCron(final int lockId, final String key) {
    return Optional.ofNullable(knownCrons.get(key))
        .orElseGet(() -> {
          queryBus.dispatch(new GetLockQuery(lockId)).cronExpressions().forEach(this::registerCron);
          return knownCrons.getOrDefault(key, key);
        });
  }

  static String cronKey(final String cron) {
    return Long.toHexString(
        UUID.nameUUIDFromBytes(cron.getBytes(StandardCharsets.UTF_8)).getMostSignificantBits());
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
                        wizard.messages.get("schedule.action.add"), ADD_PREFIX + lock.id())));
        return new Menu(
            wizard.messages.get("schedule.lock.schedules", lock.name()),
            Stream.concat(cronButtons, addButton).toList());
      }
    },
    SELECT_CRON(CRON_PREFIX) {
      @Override
      CallbackOutcome apply(final String payload, final ScheduleTelegramWizard wizard) {
        final var target = wizard.parseTarget(payload);
        return new Menu(
            wizard.messages.get("schedule.cron.select", target.cron()),
            List.of(
                List.of(
                    new InlineButton(
                        wizard.messages.get("schedule.action.edit"), EDIT_PREFIX + payload),
                    new InlineButton(
                        wizard.messages.get("schedule.action.delete"), DELETE_PREFIX + payload))));
      }
    },
    DELETE_CRON(DELETE_PREFIX) {
      @Override
      CallbackOutcome apply(final String payload, final ScheduleTelegramWizard wizard) {
        final var target = wizard.parseTarget(payload);
        return new Execute(
            new RemoveLockCronExpressionCommand(target.lockId(), target.cron()),
            wizard.messages.get("schedule.cron.deleted", target.cron()));
      }
    },
    ADD_CRON(ADD_PREFIX) {
      @Override
      CallbackOutcome apply(final String payload, final ScheduleTelegramWizard wizard) {
        final var lockId = Integer.parseInt(payload);
        return new AwaitInput(
            wizard.messages.get("schedule.cron.prompt"),
            cron -> new AddLockCronExpressionCommand(lockId, cron),
            cron -> wizard.messages.get("schedule.cron.added", cron));
      }
    },
    EDIT_CRON(EDIT_PREFIX) {
      @Override
      CallbackOutcome apply(final String payload, final ScheduleTelegramWizard wizard) {
        final var target = wizard.parseTarget(payload);
        return new AwaitInput(
            wizard.messages.get("schedule.cron.prompt"),
            newCron -> new UpdateLockCronExpressionCommand(target.lockId(), target.cron(), newCron),
            newCron -> wizard.messages.get("schedule.cron.updated", newCron));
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
