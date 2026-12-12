package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.to0pa.npc_assembler.impl.util.RichText;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// Shows text pages, then waits. With answers, the chosen answer's blocks run, then the program continues.
@ApiStatus.Internal
public final class Dialog extends Program {
    public static final int MAX_ANSWERS = 6;
    public static final int MAX_PAGES = 16;
    public static final int MAX_PAGE_LENGTH = 400;
    public static final int MAX_ANSWER_LENGTH = 64;

    // each page's text can be external: a line "Page N [hole]" that takes a Text value block
    private static final List<ExternalSetting<?>> PAGE_SETTINGS = new ArrayList<>();

    // and each answer's text: a line "Answer N [hole]"
    private static final List<ExternalSetting<?>> ANSWER_SETTINGS = new ArrayList<>();

    static {
        for (int i = 0; i < MAX_PAGES; i++) {
            PAGE_SETTINGS.add(new ExternalSetting<>("page_" + i, "npc_assembler.editor.page_line", ValueType.TEXT,
                    "page_" + i, Integer.toString(i + 1)));
        }
        for (int i = 0; i < MAX_ANSWERS; i++) {
            ANSWER_SETTINGS.add(new ExternalSetting<>("answer_" + i, "npc_assembler.editor.answer_line", ValueType.TEXT,
                    "answer_" + i, Integer.toString(i + 1)));
        }
    }

    public List<String> pages;
    public List<Answer> answers;

    public Dialog(String id, List<String> pages, List<Answer> answers) {
        super(id);
        // the codec decodes to immutable lists. Keep mutable copies so the editor can edit them
        this.pages = new ArrayList<>(pages);
        this.answers = new ArrayList<>(answers);
    }

    public static Dialog createDefault() {
        return new Dialog(null, new ArrayList<>(List.of("Hey, ${player}")), new ArrayList<>());
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.DIALOG;
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        List<ExternalSetting<?>> settings = new ArrayList<>(PAGE_SETTINGS.subList(0, Math.min(pages.size(), MAX_PAGES)));
        settings.addAll(ANSWER_SETTINGS.subList(0, Math.min(answers.size(), MAX_ANSWERS)));
        return settings;
    }

    @SuppressWarnings("unchecked")
    public static ExternalSetting<String> answerSetting(int answer) {
        return (ExternalSetting<String>) ANSWER_SETTINGS.get(answer);
    }

    /**
     * The text of an answer when shown: the Text value block's in its hole when the answer is external, else the typed one.
     */
    public String answerText(int answer) {
        String own = answers.get(answer).text;
        return answer < MAX_ANSWERS ? previewOf(answerSetting(answer), own) : own;
    }

    /**
     * Drops the external state of the answer at {@code index}, which is being removed, and moves the later ones up.
     */
    public void removeAnswerExternal(int index) {
        setExternal(answerSetting(index).key(), false);
        for (int i = index; i + 1 < MAX_ANSWERS; i++) {
            moveExternal(answerSetting(i + 1).key(), answerSetting(i).key());
        }
    }

    @Override
    public int externalBranch(ExternalSetting<?> setting) {
        return ANSWER_SETTINGS.indexOf(setting); // an answer's hole is on its own bar; pages (-1) under the title
    }

    @Override
    public @Nullable Object ownValue(ExternalSetting<?> setting) {
        int page = PAGE_SETTINGS.indexOf(setting);
        if (page >= 0 && page < pages.size()) {
            return pages.get(page);
        }
        int answer = ANSWER_SETTINGS.indexOf(setting);
        return answer >= 0 && answer < answers.size() ? answers.get(answer).text : null;
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        if (!(value instanceof String text)) {
            return;
        }
        int page = PAGE_SETTINGS.indexOf(setting);
        if (page >= 0 && page < pages.size()) {
            pages.set(page, text.length() > MAX_PAGE_LENGTH ? text.substring(0, MAX_PAGE_LENGTH) : text);
        }
        int answer = ANSWER_SETTINGS.indexOf(setting);
        if (answer >= 0 && answer < answers.size()) {
            answers.get(answer).text = text.length() > MAX_ANSWER_LENGTH ? text.substring(0, MAX_ANSWER_LENGTH) : text;
        }
    }

    @SuppressWarnings("unchecked")
    public static ExternalSetting<String> pageSetting(int page) {
        return (ExternalSetting<String>) PAGE_SETTINGS.get(page);
    }

    /**
     * The text of a page when shown: the Text value block's in its hole when the page is external, else the typed one.
     */
    public String page(int page) {
        return page < MAX_PAGES ? previewOf(pageSetting(page), pages.get(page)) : pages.get(page);
    }

    /**
     * Keeps external pages with their page when one is added at {@code index} (delta 1) or removed there (delta -1).
     */
    public void shiftPageExternals(int index, int delta) {
        if (delta > 0) {
            for (int i = Math.min(pages.size(), MAX_PAGES) - 1; i > index; i--) {
                moveExternal(pageSetting(i - 1).key(), pageSetting(i).key());
            }
        } else {
            setExternal(pageSetting(index).key(), false);
            for (int i = index; i + 1 < MAX_PAGES; i++) {
                moveExternal(pageSetting(i + 1).key(), pageSetting(i).key());
            }
        }
    }

    @Override
    public int branchCount() {
        return answers.size();
    }

    @Override
    public List<Program> branch(int index) {
        return answers.get(index).body;
    }

    @Override
    public Component branchLabel(int index) {
        return Component.literal((index + 1) + ". " + RichText.plain(answers.get(index).text));
    }

    public String displayName() {
        String text = pages.isEmpty() ? "" : RichText.plain(pages.get(0)).replace('\n', ' ');
        return text.length() > 24 ? text.substring(0, 24) + "..." : text;
    }

    @Override
    protected void write(ValueOutput output) {
        writeStrings(output, "pages", pages);
        if (!answers.isEmpty()) {
            ValueOutput.TypedOutputList<Answer> list = output.list("answers", Answer.CODEC);
            for (Answer answer : answers) {
                list.add(answer);
            }
        }
    }

    static Dialog read(String id, ValueInput input) {
        List<String> pages = readStrings(input, "pages");
        pages.replaceAll(page -> page.length() > MAX_PAGE_LENGTH ? page.substring(0, MAX_PAGE_LENGTH) : page);
        if (pages.isEmpty()) {
            pages.add("");
        }
        List<Answer> answers = new ArrayList<>();
        for (Answer answer : input.listOrEmpty("answers", Answer.CODEC)) {
            if (answers.size() >= MAX_ANSWERS) {
                break;
            }
            answers.add(answer);
        }
        return new Dialog(id, pages, answers);
    }

    @Override
    public Dialog copy() {
        List<Answer> answerCopies = new ArrayList<>();
        for (Answer answer : answers) {
            answerCopies.add(answer.copy());
        }
        return copyExternals(new Dialog(id, new ArrayList<>(pages), answerCopies));
    }

    public static final class Answer {
        public String text;
        public ShortcutKey key;
        public List<Program> body;

        public Answer(String text, ShortcutKey key, List<Program> body) {
            this.text = text;
            this.key = key;
            // the codec decodes to an immutable list. Keep a mutable copy so the editor can edit it
            this.body = new ArrayList<>(body);
        }

        public static final Codec<Answer> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("text").forGetter(answer -> answer.text),
                ShortcutKey.CODEC.optionalFieldOf("key", ShortcutKey.NONE).forGetter(answer -> answer.key),
                Program.CODEC.listOf().optionalFieldOf("body", List.of()).forGetter(answer -> answer.body)
        ).apply(instance, Answer::new));

        public Answer copy() {
            return new Answer(text, key, copyList(body));
        }
    }
}
