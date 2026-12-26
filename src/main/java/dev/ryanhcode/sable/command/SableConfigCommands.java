package dev.ryanhcode.sable.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.physics.config.PhysicsConfigData;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.FloatArgument;
import net.minecraft.commands.arguments.IntegerArgument;

public class SableConfigCommands {
   public static void register(LiteralArgumentBuilder<CommandSourceStack> sableBuilder, CommandBuildContext buildContext) {
      sableBuilder.then(
         ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                                 "config"
                              )
                              .then(
                                 Commands.literal("min_island_size")
                                    .then(Commands.argument("size", IntegerArgument.integer(0, Integer.MAX_VALUE)).executes(ctx -> {
                                       SubLevelPhysicsSystem physicsSystem = SubLevelContainer.getContainer(((CommandSourceStack)ctx.getSource()).getLevel())
                                          .physicsSystem();
                                       PhysicsConfigData config = physicsSystem.getConfig();
                                       config.minDynamicBodiesPerIsland = IntegerArgument.getInteger(ctx, "size");
                                       physicsSystem.onConfigUpdated();
                                       return 0;
                                    }))
                              ))
                           .then(
                              Commands.literal("contact_spring_natural_frequency")
                                 .then(Commands.argument("natural_frequency", FloatArgument.floatArg(0.0F)).executes(ctx -> {
                                    SubLevelPhysicsSystem physicsSystem = SubLevelContainer.getContainer(((CommandSourceStack)ctx.getSource()).getLevel())
                                       .physicsSystem();
                                    PhysicsConfigData config = physicsSystem.getConfig();
                                    config.contactSpringFrequency = FloatArgument.getFloat(ctx, "natural_frequency");
                                    physicsSystem.onConfigUpdated();
                                    return 0;
                                 }))
                           ))
                        .then(
                           Commands.literal("contact_spring_damping_ratio")
                              .then(Commands.argument("damping_ratio", FloatArgument.floatArg(0.0F)).executes(ctx -> {
                                 SubLevelPhysicsSystem physicsSystem = SubLevelContainer.getContainer(((CommandSourceStack)ctx.getSource()).getLevel())
                                    .physicsSystem();
                                 PhysicsConfigData config = physicsSystem.getConfig();
                                 config.contactSpringDampingRatio = FloatArgument.getFloat(ctx, "damping_ratio");
                                 physicsSystem.onConfigUpdated();
                                 return 0;
                              }))
                        ))
                     .then(
                        Commands.literal("solver_iterations")
                           .then(Commands.argument("iterations", IntegerArgument.integer(0, Integer.MAX_VALUE)).executes(ctx -> {
                              SubLevelPhysicsSystem physicsSystem = SubLevelContainer.getContainer(((CommandSourceStack)ctx.getSource()).getLevel())
                                 .physicsSystem();
                              PhysicsConfigData config = physicsSystem.getConfig();
                              config.solverIterations = IntegerArgument.getInteger(ctx, "iterations");
                              physicsSystem.onConfigUpdated();
                              return 0;
                           }))
                     ))
                  .then(
                     Commands.literal("stabilization_iterations")
                        .then(Commands.argument("iterations", IntegerArgument.integer(0, Integer.MAX_VALUE)).executes(ctx -> {
                           SubLevelPhysicsSystem physicsSystem = SubLevelContainer.getContainer(((CommandSourceStack)ctx.getSource()).getLevel())
                              .physicsSystem();
                           PhysicsConfigData config = physicsSystem.getConfig();
                           config.stabilizationIterations = IntegerArgument.getInteger(ctx, "iterations");
                           physicsSystem.onConfigUpdated();
                           return 0;
                        }))
                  ))
               .then(
                  Commands.literal("pgs_iterations").then(Commands.argument("iterations", IntegerArgument.integer(0, Integer.MAX_VALUE)).executes(ctx -> {
                     SubLevelPhysicsSystem physicsSystem = SubLevelContainer.getContainer(((CommandSourceStack)ctx.getSource()).getLevel()).physicsSystem();
                     PhysicsConfigData config = physicsSystem.getConfig();
                     config.pgsIterations = IntegerArgument.getInteger(ctx, "iterations");
                     physicsSystem.onConfigUpdated();
                     return 0;
                  }))
               ))
            .then(Commands.literal("substeps").then(Commands.argument("substeps", IntegerArgument.integer(0, Integer.MAX_VALUE)).executes(ctx -> {
               SubLevelPhysicsSystem physicsSystem = SubLevelContainer.getContainer(((CommandSourceStack)ctx.getSource()).getLevel()).physicsSystem();
               PhysicsConfigData config = physicsSystem.getConfig();
               config.substepsPerTick = IntegerArgument.getInteger(ctx, "substeps");
               physicsSystem.onConfigUpdated();
               return 0;
            })))
      );
   }
}
