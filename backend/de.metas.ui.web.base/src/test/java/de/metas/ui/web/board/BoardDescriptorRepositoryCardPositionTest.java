package de.metas.ui.web.board;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/*
 * #%L
 * de.metas.ui.web.base
 * %%
 * Copyright (C) 2026 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

/**
 * Where a card lands in a lane when the position sent by the user counts only the cards this user sees.
 */
class BoardDescriptorRepositoryCardPositionTest
{
	// cards the user sees
	private static final int A = 1;
	private static final int B = 2;
	private static final int C = 3;
	/** a card that is not in the lane yet */
	private static final int X = 9;
	// cards the user does not see
	private static final int H1 = 101;
	private static final int H2 = 102;

	private static final Set<Integer> VISIBLE = ImmutableSet.of(A, B, C, X);

	static Stream<Arguments> partlyVisibleLanes()
	{
		return Stream.of(
				// what, lane, card, position, expected
				Arguments.of("moved behind the only other visible card", ImmutableList.of(H1, H2, B, C), B, 1, ImmutableList.of(H1, H2, C, B)),
				Arguments.of("stays before the other visible card", ImmutableList.of(H1, H2, B, C), B, 0, ImmutableList.of(H1, H2, B, C)),
				Arguments.of("moved to the top of what the user sees", ImmutableList.of(A, H1, B, H2, C), C, 0, ImmutableList.of(C, A, H1, B, H2)),
				Arguments.of("moved before the second visible card", ImmutableList.of(A, H1, B, H2, C), C, 1, ImmutableList.of(A, H1, C, B, H2)),
				Arguments.of("moved down by one", ImmutableList.of(A, H1, B, H2, C), A, 1, ImmutableList.of(H1, B, H2, A, C)),
				Arguments.of("position after the last visible card", ImmutableList.of(A, H1, B, H2, C), A, 2, ImmutableList.of(H1, B, H2, C, A)),
				Arguments.of("position beyond the visible cards", ImmutableList.of(A, B, H1), A, 7, ImmutableList.of(B, A, H1)),
				Arguments.of("position MAX_VALUE", ImmutableList.of(A, B, H1), A, Integer.MAX_VALUE, ImmutableList.of(B, A, H1)),
				Arguments.of("negative position", ImmutableList.of(A, B, H1), A, -1, ImmutableList.of(B, A, H1)),
				Arguments.of("new card at the top", ImmutableList.of(H1, A, H2), X, 0, ImmutableList.of(H1, X, A, H2)),
				Arguments.of("new card behind the visible card", ImmutableList.of(H1, A, H2), X, 1, ImmutableList.of(H1, A, X, H2)),
				Arguments.of("new card, position MAX_VALUE", ImmutableList.of(H1, A, H2), X, Integer.MAX_VALUE, ImmutableList.of(H1, A, X, H2)),
				Arguments.of("new card, no visible card in the lane", ImmutableList.of(H1, H2), X, 0, ImmutableList.of(H1, H2, X)),
				Arguments.of("the only visible card of the lane", ImmutableList.of(H1, B, H2), B, 0, ImmutableList.of(H1, H2, B)),
				Arguments.of("new card, empty lane", ImmutableList.of(), X, 0, ImmutableList.of(X)));
	}

	@ParameterizedTest(name = "{0}: {2} to position {3} in {1}")
	@MethodSource("partlyVisibleLanes")
	void userSeesPartOfTheLane(final String what, final List<Integer> laneCardIds, final int cardId, final int position, final List<Integer> expected)
	{
		assertThat(BoardDescriptorRepository.placeCardAtVisiblePosition(laneCardIds, VISIBLE, cardId, position))
				.as(what)
				.isEqualTo(expected);
	}

	/** How a card was placed before positions were counted in visible cards; kept here as the reference. */
	private static List<Integer> placedAsBefore(final List<Integer> laneCardIds, final int cardId, final int position)
	{
		final List<Integer> cardIds = new ArrayList<>(laneCardIds);
		if (position < 0)
		{
			cardIds.remove((Object)cardId);
			cardIds.add(cardId);
		}
		else if (position == Integer.MAX_VALUE || position > cardIds.size() - 1)
		{
			cardIds.remove((Object)cardId);
			cardIds.add(cardId);
		}
		else
		{
			cardIds.remove((Object)cardId);
			cardIds.add(position, cardId);
		}
		return cardIds;
	}

	private static List<List<Integer>> lanesUpToFourCards()
	{
		return ImmutableList.of(
				ImmutableList.of(),
				ImmutableList.of(1),
				ImmutableList.of(1, 2),
				ImmutableList.of(1, 2, 3),
				ImmutableList.of(1, 2, 3, 4));
	}

	private static List<Integer> positionsFor(final List<Integer> laneCardIds)
	{
		final List<Integer> positions = new ArrayList<>();
		for (int position = -2; position <= laneCardIds.size() + 2; position++)
		{
			positions.add(position);
		}
		positions.add(Integer.MAX_VALUE);
		return positions;
	}

	/** @return each card of the lane (a move within the lane) and one that is not in it (a new card, or one coming from another lane) */
	private static List<Integer> cardsToPlace(final List<Integer> laneCardIds)
	{
		return ImmutableList.<Integer>builder().addAll(laneCardIds).add(X).build();
	}

	@Test
	void userSeesAllCards_placedExactlyAsBefore()
	{
		final SoftAssertions softly = new SoftAssertions();
		for (final List<Integer> laneCardIds : lanesUpToFourCards())
		{
			final Set<Integer> allVisible = ImmutableSet.<Integer>builder().addAll(laneCardIds).add(X).build();
			for (final int cardId : cardsToPlace(laneCardIds))
			{
				for (final int position : positionsFor(laneCardIds))
				{
					softly.assertThat(BoardDescriptorRepository.placeCardAtVisiblePosition(laneCardIds, allVisible, cardId, position))
							.as("card %s to position %s in %s", cardId, position, laneCardIds)
							.isEqualTo(placedAsBefore(laneCardIds, cardId, position));
				}
			}
		}
		softly.assertAll();
	}

	@Test
	void anyVisibility_otherCardsKeepTheirOrder_andTheCardIsAtThePositionTheUserSees()
	{
		final SoftAssertions softly = new SoftAssertions();
		for (final List<Integer> laneCardIds : lanesUpToFourCards())
		{
			for (int visibleBits = 0; visibleBits < (1 << laneCardIds.size()); visibleBits++)
			{
				final ImmutableSet.Builder<Integer> visibleBuilder = ImmutableSet.<Integer>builder().add(X);
				for (int i = 0; i < laneCardIds.size(); i++)
				{
					if ((visibleBits & (1 << i)) != 0)
					{
						visibleBuilder.add(laneCardIds.get(i));
					}
				}
				final Set<Integer> visible = visibleBuilder.build();

				for (final int cardId : cardsToPlace(laneCardIds))
				{
					final List<Integer> others = laneCardIds.stream().filter(id -> id != cardId).collect(Collectors.toList());
					final List<Integer> visibleOthers = others.stream().filter(visible::contains).collect(Collectors.toList());

					for (final int position : positionsFor(laneCardIds))
					{
						final String what = String.format("card %s to position %s in %s, visible %s", cardId, position, laneCardIds, visible);
						final List<Integer> result = BoardDescriptorRepository.placeCardAtVisiblePosition(laneCardIds, visible, cardId, position);

						softly.assertThat(result.stream().filter(id -> id != cardId).collect(Collectors.toList()))
								.as("other cards: " + what)
								.isEqualTo(others);

						if (visibleOthers.isEmpty())
						{
							softly.assertThat(result.indexOf(cardId)).as("last in the lane: " + what).isEqualTo(result.size() - 1);
						}
						else
						{
							final int expectedVisiblePosition = position < 0 || position > visibleOthers.size() ? visibleOthers.size() : position;
							softly.assertThat(result.stream().filter(id -> id == cardId || visibleOthers.contains(id)).collect(Collectors.toList()).indexOf(cardId))
									.as("position among the visible cards: " + what)
									.isEqualTo(expectedVisiblePosition);

							// a card placed behind all visible cards follows the last of them directly
							if (expectedVisiblePosition == visibleOthers.size())
							{
								softly.assertThat(result.indexOf(cardId))
										.as("directly behind the last visible card: " + what)
										.isEqualTo(result.indexOf(visibleOthers.get(visibleOthers.size() - 1)) + 1);
							}
						}
					}
				}
			}
		}
		softly.assertAll();
	}
}
