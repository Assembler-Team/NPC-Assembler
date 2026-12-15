package net.to0pa.npc_assembler.impl.host;

import com.macuguita.npcasm.TickBudget;
import com.macuguita.npcasm.Vm;
import com.macuguita.npcasm.VmError;
import com.macuguita.npcasm.host.HostResult;
import com.macuguita.npcasm.host.LinkedModule;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * One program running for one player: feeds what happens in the game (answers, passing ticks) back into the VM.
 */
@ApiStatus.Internal
public final class ProgramRun<C extends HostContext> {
    private final Vm<C> vm;
    // the Suspension being waited on: a host function can replace it without the program going on
    private @Nullable Object waiting;
    private int ticksLeft;

    public ProgramRun(LinkedModule<C> module, C context) {
        this.vm = new Vm<>(module, context);
    }

    public ProgramRun(LinkedModule<C> module, C context, TickBudget budget) {
        this.vm = new Vm<>(module, context, budget);
    }

    public Vm.Status start(String entry) {
        vm.start(entry);
        waitFor(vm.suspension().orElse(null));
        return vm.status();
    }

    /**
     * The player finished reading the dialog, or picked {@code answer} of it. Anything that does not fit what is
     * shown is ignored: this comes from the client.
     *
     * @return whether the answer was taken
     */
    public boolean answer(int answer) {
        if (!(waiting instanceof Suspension.Dialog dialog)) {
            return false;
        }
        if (dialog.choices() > 0 && (answer < 0 || answer >= dialog.choices())) {
            return false;
        }
        waiting = null;
        if (dialog.then() == null) {
            resume(dialog.choices() > 0 ? (long) answer : null);
            return true;
        }
        HostResult result = dialog.then().apply(answer);
        if (result instanceof HostResult.Suspend suspended) {
            waitFor(suspended.token());
        } else if (result instanceof HostResult.Value returned) {
            resume(returned.value());
        }
        return true;
    }

    public void tick() {
        if (vm.status() == Vm.Status.PAUSED) {
            vm.proceed();
            waitFor(vm.suspension().orElse(null));
        } else if (waiting instanceof Suspension.Delay && --ticksLeft <= 0
                || waiting instanceof Suspension.Until until && until.done().getAsBoolean()) {
            resume(null);
        }
    }

    private void resume(@Nullable Object value) {
        waiting = null;
        // the program may have been killed while the value was being decided
        if (vm.status() == Vm.Status.SUSPENDED) {
            vm.resume(value);
            waitFor(vm.suspension().orElse(null));
        }
    }

    private void waitFor(@Nullable Object token) {
        waiting = token;
        if (token instanceof Suspension.Delay delay) {
            ticksLeft = delay.ticks();
        }
    }

    public void kill() {
        vm.kill();
    }

    public Vm.Status status() {
        return vm.status();
    }

    public Optional<VmError> error() {
        return vm.error();
    }
}
