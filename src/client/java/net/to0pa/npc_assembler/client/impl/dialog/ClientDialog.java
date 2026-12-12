package net.to0pa.npc_assembler.client.impl.dialog;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.to0pa.npc_assembler.client.impl.ClientPacketDistributor;
import net.to0pa.npc_assembler.client.impl.SoundPackAudio;
import net.to0pa.npc_assembler.client.impl.editor.EditorScreen;
import net.to0pa.npc_assembler.impl.block.NpcInfo;
import net.to0pa.npc_assembler.impl.network.clientbound.AnswerView;
import net.to0pa.npc_assembler.impl.network.serverbound.ServerboundChooseAnswer;
import net.to0pa.npc_assembler.impl.network.serverbound.ServerboundExitDialog;
import net.to0pa.npc_assembler.impl.registry.NpcAssemblerContent;
import net.to0pa.npc_assembler.impl.server.SoundPacks;
import org.jetbrains.annotations.ApiStatus;

import java.util.Optional;
import java.util.List;
import java.util.function.Supplier;

@ApiStatus.Internal
public final class ClientDialog {
    private static ClientDialog current;
    private static Screen returnTo;

    private int sequence;
    private int entityId = -1;
    private NpcInfo info;
    private List<String> pages;
    private List<AnswerView> answers;
    private int page;
    private boolean more;
    private float shown;
    private int pageLength = Integer.MAX_VALUE;
    private int selected;
    private boolean waiting;
    private boolean hidden;
    private int age;

    private ClientDialog() {}

    private SoundPacks.SoundPack soundPack;

    public static ClientDialog current() {
        return current;
    }

    public static boolean isActive() {
        return current != null;
    }

    /**
     * True while a chat started from the editor's Test button runs, including its cinematic pauses
     * (the editor reopens when it ends).
     */
    public static boolean isTesting() {
        return returnTo != null;
    }

    /**
     * The screen that comes back when the chat ends.
     */
    public static Optional<Screen> screenBehind() {
        return Optional.ofNullable(returnTo);
    }

    public static boolean shouldFreeze() {
        return current != null && current.info.freezePlayer;
    }

    public boolean canExit() {
        return info != null && info.allowExit;
    }

    public static void show(int sequence, int entityId, NpcInfo info, List<String> pages, List<AnswerView> answers) {
        show(sequence, entityId, info, pages, answers, false);
    }

    public static void show(int sequence, int entityId, NpcInfo info, List<String> pages, List<AnswerView> answers,
                            boolean more) {
        Minecraft mc = Minecraft.getInstance();
        if (current == null) {
            current = new ClientDialog();
            if (mc.screen != null) {
                returnTo = mc.screen instanceof EditorScreen ? mc.screen : null;
                mc.setScreen(null);
            }
        }
        ClientDialog d = current;
        d.sequence = sequence;
        d.entityId = entityId;
        d.info = info;
        d.soundPack = SoundPacks.of(info);
        d.pages = pages.isEmpty() ? List.of("") : pages;
        d.answers = answers;
        d.more = more;
        d.page = 0;
        d.shown = 0;
        d.pageLength = Integer.MAX_VALUE;
        d.selected = 0;
        d.waiting = false;
        if (d.hidden) {
            d.hidden = false;
            d.age = 0; // fades in again
        }
    }

    public static void hide() {
        if (current != null) {
            current.hidden = true;
            current.waiting = true;
        }
    }

    boolean isHidden() {
        return hidden;
    }

    public static void close() {
        // a popup still waiting for a page must not carry over to the next conversation
        // (e.g. a Reward at the end of a dialog showing again when the limit is reached next time)
        ItemPopup.clear();
        current = null;
        if (returnTo != null) {
            Screen screen = returnTo;
            returnTo = null;
            Minecraft.getInstance().setScreen(screen);
        }
    }

    public static void pause() {
        current = null;
        Screen screen = Minecraft.getInstance().screen;
        if (returnTo == null && screen instanceof EditorScreen) {
            returnTo = screen;
        }
    }

    public static void reset() {
        ItemPopup.clear();
        current = null;
        returnTo = null;
    }

    long pageKey() {
        return ((long) sequence << 20) + page;
    }

    public NpcInfo info() {
        return info;
    }

    public int entityId() {
        return entityId;
    }

    String pageText() {
        return pages.get(page);
    }

    public List<String> pages() {
        return pages;
    }

    public List<AnswerView> answers() {
        return answers;
    }

    int selected() {
        return selected;
    }

    int shownCharacters() {
        return (int) shown;
    }

    public int age() {
        return age;
    }

    boolean isWaiting() {
        return waiting;
    }

    void setPageLength(int length) {
        this.pageLength = length;
    }

    boolean isPageDone() {
        return shown >= pageLength;
    }

    boolean hasMore() {
        return more;
    }

    boolean isLastPage() {
        return page >= pages.size() - 1;
    }

    boolean showsAnswers() {
        return isLastPage() && isPageDone() && !answers.isEmpty();
    }

    public void tick() {
        age++;
        if (!isPageDone()) {
            int before = (int) shown;
            shown += info.typingSpeed;
            int after = (int) shown;
            if (after < pageLength) {
                SoundPackAudio.typed(soundPack, before, after);
            }
        }
    }

    public void confirm() {
        if (waiting) {
            return;
        }
        if (!isPageDone()) {
            shown = pageLength;
            return;
        }
        if (!isLastPage()) {
            page++;
            shown = 0;
            pageLength = Integer.MAX_VALUE;
            playSound(NpcAssemblerContent.SOUND_CONFIRM, 1.0F);
            return;
        }
        send(answers.isEmpty() ? -1 : selected);
    }

    public void move(int direction) {
        if (!showsAnswers() || waiting) {
            return;
        }
        int size = answers.size();
        selected = ((selected + direction) % size + size) % size;
        playSound(NpcAssemblerContent.SOUND_SELECT, 1.0F);
    }

    private void send(int answer) {
        waiting = true;
        playSound(NpcAssemblerContent.SOUND_CONFIRM, 1.0F);
        ClientPacketDistributor.sendToServer(new ServerboundChooseAnswer(sequence, answer));
    }

    // Leaves the dialog early with the exit key. The server ends the session when the NPC allows it
    // and closes the box itself, so nothing is waited for here.
    public void exit() {
        if (canExit()) {
            ClientPacketDistributor.sendToServer(new ServerboundExitDialog(sequence));
        }
    }

    private static void playSound(Supplier<SoundEvent> sound, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound.get(), pitch, 0.6F));
    }
}
