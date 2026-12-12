package net.to0pa.npc_assembler.impl.host;

import net.to0pa.npc_assembler.impl.block.Dialog;
import net.to0pa.npc_assembler.impl.block.ItemSpec;
import net.to0pa.npc_assembler.impl.block.Wait;
import net.to0pa.npc_assembler.vm.HostObject;
import net.to0pa.npc_assembler.vm.ValueList;
import net.to0pa.npc_assembler.vm.VmFault;
import net.to0pa.npc_assembler.vm.host.Effect;
import net.to0pa.npc_assembler.vm.host.HostFunction;
import net.to0pa.npc_assembler.vm.host.HostRegistry;
import net.to0pa.npc_assembler.vm.host.HostResult;
import net.to0pa.npc_assembler.vm.host.Type;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

/**
 * The host functions and globals every program can use. Names and parameters are saved in modules: a change that
 * breaks old ones needs a new version of the function.
 */
@ApiStatus.Internal
public final class BuiltinHost {
    public static final String ENTITY = "mc:entity";

    private static final Type ITEM = Type.obj(ItemHandle.KIND);
    private static final Type TEXTS = Type.listOf(Type.STR);
    private static final Set<String> SHORTCUT_KEYS = Set.of("none", "use", "jump", "sneak", "alt");

    private BuiltinHost() {}

    /**
     * @param items decodes the payload of an {@code npc:item} constant
     */
    public static <C extends HostContext> HostRegistry<C> registry(Function<String, HostObject> items) {
        HostRegistry<C> registry = new HostRegistry<>();
        registry.global("npc:player", Type.obj(ENTITY), HostContext::player);
        registry.global("npc:self", Type.obj(ENTITY).orNil(), HostContext::self);
        registry.constantType(ItemHandle.KIND, items);
        std(registry);
        dialog(registry);
        uses(registry);
        items(registry);
        return registry;
    }

    private static <C extends HostContext> HostFunction.Builder<C> function(String name, Effect effect) {
        return HostFunction.<C>builder(name, 1).effect(effect);
    }

    private static <C extends HostContext> void std(HostRegistry<C> registry) {
        registry.register(BuiltinHost.<C>function("std:fill", Effect.READ)
                .param("text", Type.STR).returns(Type.STR)
                .impl((context, args) -> HostResult.value(context.fill((String) args[0]))));
        registry.register(BuiltinHost.<C>function("std:replace", Effect.PURE)
                .param("text", Type.STR).param("find", Type.STR).param("with", Type.STR).returns(Type.STR)
                .impl((context, args) -> HostResult.value(replace((String) args[0], (String) args[1], (String) args[2]))));
        registry.register(BuiltinHost.<C>function("std:contains", Effect.PURE)
                .param("text", Type.STR).param("part", Type.STR).returns(Type.BOOL)
                .impl((context, args) -> HostResult.value(((String) args[0]).contains((String) args[1]))));
        registry.register(BuiltinHost.<C>function("std:starts_with", Effect.PURE)
                .param("text", Type.STR).param("start", Type.STR).returns(Type.BOOL)
                .impl((context, args) -> HostResult.value(((String) args[0]).startsWith((String) args[1]))));
        registry.register(BuiltinHost.<C>function("std:floor", Effect.PURE)
                .param("value", Type.NUM).returns(Type.INT)
                .impl((context, args) -> HostResult.value(whole(Math.floor((Double) args[0])))));
        registry.register(BuiltinHost.<C>function("std:ceil", Effect.PURE)
                .param("value", Type.NUM).returns(Type.INT)
                .impl((context, args) -> HostResult.value(whole(Math.ceil((Double) args[0])))));
        registry.register(BuiltinHost.<C>function("std:round", Effect.PURE)
                .param("value", Type.NUM).returns(Type.INT)
                .impl((context, args) -> HostResult.value(whole(Math.floor((Double) args[0] + 0.5)))));
        // both ends are included
        registry.register(BuiltinHost.<C>function("std:random_int", Effect.READ)
                .param("low", Type.INT).param("high", Type.INT).returns(Type.INT)
                .impl((context, args) -> {
                    long low = Math.min((Long) args[0], (Long) args[1]);
                    long high = Math.max((Long) args[0], (Long) args[1]);
                    if (high == Long.MAX_VALUE) {
                        throw new VmFault("std:random_int: the upper end is too big");
                    }
                    return HostResult.value(context.random().nextLong(low, high + 1));
                }));
        registry.register(BuiltinHost.<C>function("std:random_float", Effect.READ)
                .returns(Type.NUM)
                .impl((context, args) -> HostResult.value(context.random().nextDouble())));
    }

    private static String replace(String text, String find, String with) {
        return find.isEmpty() ? text : text.replace(find, with);
    }

    private static long whole(double value) {
        if (Double.isNaN(value) || Math.abs(value) >= 0x1p63) {
            throw new VmFault(value + " is not a whole number");
        }
        return (long) value;
    }

    private static <C extends HostContext> void dialog(HostRegistry<C> registry) {
        // gives the index of the picked answer, or nil when there are none
        registry.register(BuiltinHost.<C>function("npc_assembler:dialog.show", Effect.WRITE)
                .param("pages", TEXTS)
                .optionalParam("answers", TEXTS.orNil(), null)
                .optionalParam("keys", TEXTS.orNil(), null)
                .optionalParam("more", Type.BOOL, false)
                .returns(Type.INT.orNil())
                .impl((context, args) -> {
                    List<String> pages = strings((ValueList) args[0], Dialog.MAX_PAGES, Dialog.MAX_PAGE_LENGTH, "pages");
                    if (pages.isEmpty()) {
                        pages = List.of("");
                    }
                    List<HostContext.Answer> answers = answers((ValueList) args[1], (ValueList) args[2]);
                    context.showDialog(pages, answers, (Boolean) args[3]);
                    return HostResult.suspend(new Suspension.Dialog(answers.size()));
                }));
        registry.register(BuiltinHost.<C>function("npc_assembler:wait.ticks", Effect.WRITE)
                .param("ticks", Type.INT)
                .optionalParam("keep_focus", Type.BOOL, false)
                .impl((context, args) -> {
                    int ticks = (int) Math.min((Long) args[0], Wait.MAX_AMOUNT * 20L);
                    if (ticks <= 0) {
                        return HostResult.nil();
                    }
                    context.hideDialog((Boolean) args[1]);
                    return HostResult.suspend(new Suspension.Delay(ticks));
                }));
    }

    private static List<String> strings(ValueList list, int maxSize, int maxLength, String name) {
        if (list.size() > maxSize) {
            throw new VmFault("at most " + maxSize + " " + name);
        }
        List<String> strings = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            String text = (String) list.get(i);
            strings.add(text.length() > maxLength ? text.substring(0, maxLength) : text);
        }
        return strings;
    }

    private static List<HostContext.Answer> answers(@Nullable ValueList texts, @Nullable ValueList keys) {
        List<HostContext.Answer> answers = new ArrayList<>();
        if (texts == null) {
            return answers;
        }
        List<String> shown = strings(texts, Dialog.MAX_ANSWERS, Dialog.MAX_ANSWER_LENGTH, "answers");
        for (int i = 0; i < shown.size(); i++) {
            String key = keys != null && i < keys.size() ? ((String) keys.get(i)).toLowerCase(Locale.ROOT) : "none";
            if (!SHORTCUT_KEYS.contains(key)) {
                throw new VmFault("unknown shortcut key " + key);
            }
            answers.add(new HostContext.Answer(shown.get(i), key));
        }
        return answers;
    }

    private static <C extends HostContext> void uses(HostRegistry<C> registry) {
        registry.register(BuiltinHost.<C>function("npc_assembler:uses.by_player", Effect.READ)
                .param("key", Type.STR).returns(Type.INT)
                .impl((context, args) -> HostResult.value((long) context.usesByPlayer((String) args[0]))));
        registry.register(BuiltinHost.<C>function("npc_assembler:uses.by_all", Effect.READ)
                .param("key", Type.STR).returns(Type.INT)
                .impl((context, args) -> HostResult.value((long) context.usesByEveryone((String) args[0]))));
        registry.register(BuiltinHost.<C>function("npc_assembler:uses.add", Effect.WRITE)
                .param("key", Type.STR)
                .impl((context, args) -> {
                    context.addUse((String) args[0]);
                    return HostResult.nil();
                }));
    }

    // a count argument that is left out (or nil) means the item's own amount
    private static int count(ItemHandle item, @Nullable Object count) {
        return count == null ? item.count() : (int) Math.max(1, Math.min((Long) count, ItemSpec.MAX_COUNT));
    }

    private static <C extends HostContext> void items(HostRegistry<C> registry) {
        registry.register(BuiltinHost.<C>function("npc_assembler:item.of", Effect.PURE)
                .param("id", Type.STR).optionalParam("count", Type.INT, 1L).returns(ITEM)
                .impl((context, args) -> HostResult.value(
                        context.item((String) args[0], (int) Math.max(1, Math.min((Long) args[1], ItemSpec.MAX_COUNT))))));
        registry.register(BuiltinHost.<C>function("npc_assembler:item.name", Effect.READ)
                .param("item", ITEM).returns(Type.STR)
                .impl((context, args) -> HostResult.value(context.itemName((ItemHandle) args[0]))));
        registry.register(BuiltinHost.<C>function("npc_assembler:item.count", Effect.PURE)
                .param("item", ITEM).returns(Type.INT)
                .impl((context, args) -> HostResult.value((long) ((ItemHandle) args[0]).count())));
        // how many of the item the player carries
        registry.register(BuiltinHost.<C>function("npc_assembler:inv.count", Effect.READ)
                .param("item", ITEM).returns(Type.INT)
                .impl((context, args) -> HostResult.value((long) context.countItems((ItemHandle) args[0]))));
        registry.register(BuiltinHost.<C>function("npc_assembler:inv.give", Effect.WRITE)
                .param("item", ITEM)
                .optionalParam("count", Type.INT.orNil(), null)
                .optionalParam("popup", Type.BOOL, true)
                .returns(Type.BOOL)
                .impl((context, args) -> {
                    ItemHandle item = (ItemHandle) args[0];
                    int count = count(item, args[1]);
                    boolean given = context.giveItems(item, count);
                    if (given && (Boolean) args[2]) {
                        context.showItemPopup(HostContext.PopupKind.GIFT, item, count);
                    }
                    return HostResult.value(given);
                }));
        registry.register(BuiltinHost.<C>function("npc_assembler:inv.take", Effect.WRITE)
                .param("item", ITEM)
                .optionalParam("count", Type.INT.orNil(), null)
                .returns(Type.BOOL)
                .impl((context, args) -> {
                    ItemHandle item = (ItemHandle) args[0];
                    return HostResult.value(context.takeItems(item, count(item, args[1])));
                }));
        registry.register(BuiltinHost.<C>function("npc_assembler:inv.popup", Effect.WRITE)
                .param("item", ITEM)
                .param("kind", Type.STR)
                .optionalParam("count", Type.INT.orNil(), null)
                .impl((context, args) -> {
                    ItemHandle item = (ItemHandle) args[0];
                    context.showItemPopup(popupKind((String) args[1]), item, count(item, args[2]));
                    return HostResult.nil();
                }));
    }

    private static HostContext.PopupKind popupKind(String name) {
        return switch (name) {
            case "missing" -> HostContext.PopupKind.MISSING;
            case "has_items" -> HostContext.PopupKind.HAS_ITEMS;
            case "gift" -> HostContext.PopupKind.GIFT;
            default -> throw new VmFault("unknown popup " + name);
        };
    }
}
