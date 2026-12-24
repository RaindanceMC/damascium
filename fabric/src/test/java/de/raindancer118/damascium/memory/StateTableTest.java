package de.raindancer118.damascium.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class StateTableTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static StateTable of(List<? extends StateHolder<?, ?>> all) {
		return StateTable.of(all, all.stream().map(state -> state.values).toList());
	}

	@Test
	void everyStateOfEveryBlockHasTheNeighboursMinecraftGivesIt() {
		int checked = 0;
		for (var block : BuiltInRegistries.BLOCK) {
			var all = block.getStateDefinition().getPossibleStates();
			var states = of(all);
			assertNotNull(states, () -> block + " is ordered differently");
			for (int i = 0; i < all.size(); i++) {
				for (var property : all.get(i).getProperties()) {
					for (var value : property.getPossibleValues()) {
						assertSame(set(all.get(i), property, value), states.withValue(i, property, value));
						checked++;
					}
				}
			}
		}
		assertEquals(true, checked > 100_000);
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	private static Object set(StateHolder state, Property property, Object value) {
		return state.setValue(property, (Comparable) value);
	}

	@Test
	void slimValuesAreTheSame() {
		for (var state : Blocks.OAK_STAIRS.getStateDefinition().getPossibleStates()) {
			var slim = of(Blocks.OAK_STAIRS.getStateDefinition().getPossibleStates()).shareProperties(state.values);
			assertEquals(state.values, slim);
			assertEquals(List.copyOf(state.values.keySet()), List.copyOf(slim.keySet()));
			assertSame(state.getValue(BlockStateProperties.HALF), slim.get(BlockStateProperties.HALF));
		}
	}

	@Test
	void unknownPropertiesAndValuesHaveNoState() {
		var states = of(Blocks.OAK_STAIRS.getStateDefinition().getPossibleStates());
		assertNull(states.withValue(0, BlockStateProperties.AGE_1, 1));
		assertNull(states.withValue(0, BlockStateProperties.HALF, "sideways"));
	}

	@Test
	void anotherOrderIsNoticed() {
		var turned = Blocks.OAK_STAIRS.getStateDefinition().getPossibleStates().reverse();
		assertNull(of(turned));
	}
}
