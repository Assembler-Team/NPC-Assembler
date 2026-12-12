package net.to0pa.npc_assembler.impl.host;

import net.to0pa.npc_assembler.vm.Vm;
import net.to0pa.npc_assembler.vm.VmError;
import net.to0pa.npc_assembler.vm.host.LinkedModule;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * One program running for one player: feeds what happens in the game (answers, passing ticks) back into the VM.
 */
@ApiStatus.Internal
public final class ProgramRun<C extends HostContext> {
    private final Vm<C> vm;
    private int ticksLeft;

    public ProgramRun(LinkedModule<C> module, C context) {
        this.vm = new Vm<>(module, context);
    }

    public Vm.Status start(String entry) {
        return waitFor(vm.start(entry));
    }

    /**
     * The player finished reading the dialog, or picked {@code answer} of it. Anything that does not fit what is
     * shown is ignored: this comes from the client.
     *
     * @return whether the program went on
     */
    public boolean answer(int answer) {
        if (!(vm.suspension() instanceof Suspension.Dialog dialog)) {
            return false;
        }
        if (dialog.choices() > 0 && (answer < 0 || answer >= dialog.choices())) {
            return false;
        }
        waitFor(vm.resume(dialog.choices() > 0 ? (Object) (long) answer : null));
        return true;
    }

    public void tick() {
        if (vm.suspension() instanceof Suspension.Delay && --ticksLeft <= 0) {
            waitFor(vm.resume(null));
        }
    }

    private Vm.Status waitFor(Vm.Status status) {
        if (vm.suspension() instanceof Suspension.Delay delay) {
            ticksLeft = delay.ticks();
        }
        return status;
    }

    public void kill() {
        vm.kill();
    }

    public Vm.Status status() {
        return vm.status();
    }

    public @Nullable VmError error() {
        return vm.error();
    }
}
