package com.quattrum;

import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class QuattrumMain implements ModInitializer {
    private static final String TAG = "quattrum_test";

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
            dispatcher.register(Commands.literal("quattrum")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("test").executes(QuattrumMain::test))
                .then(Commands.literal("clear").executes(QuattrumMain::clear))));
    }

    private static int test(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        ServerLevel level = source.getLevel();
        Vec3 p = source.getPosition();

        for (int i = 0; i < 300; i++) {
            ItemEntity item = new ItemEntity(level, p.x + 4, p.y + 1, p.z, new ItemStack(Items.IRON_SWORD));
            item.setDeltaMovement(Vec3.ZERO);
            item.setNeverPickUp();
            item.addTag(TAG);
            level.addFreshEntity(item);
        }
        for (int i = 0; i < 60; i++) {
            Zombie zombie = EntityType.ZOMBIE.create(level);
            if (zombie == null) continue;
            zombie.moveTo(p.x + (i % 10) * 2 - 9, p.y, p.z + 10 + (i / 10) * 6, 180, 0);
            zombie.setNoAi(true);
            zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            zombie.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            zombie.addTag(TAG);
            level.addFreshEntity(zombie);
        }
        level.sendParticles(ParticleTypes.FLAME, p.x, p.y + 2, p.z + 6, 3000, 4, 2, 4, 0.02);
        source.sendSuccess(() -> Component.literal("Тестовая сцена создана. Убрать: /quattrum clear"), false);
        return 1;
    }

    private static int clear(CommandContext<CommandSourceStack> context) {
        List<Entity> found = new ArrayList<>();
        for (Entity entity : context.getSource().getLevel().getAllEntities()) {
            if (entity.getTags().contains(TAG)) found.add(entity);
        }
        found.forEach(Entity::discard);
        context.getSource().sendSuccess(() -> Component.literal("Удалено: " + found.size()), false);
        return found.size();
    }
}
