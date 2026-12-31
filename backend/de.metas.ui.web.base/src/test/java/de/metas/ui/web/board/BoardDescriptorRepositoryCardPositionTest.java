package de.metas.ui.web.board;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.Set;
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
 * Where a card lands in a lane. The position sent by the user counts only the cards this user sees.
 */
class BoardDescriptorRepositoryCardPositionTest
{
	// cards the user sees
	private static final int A = 1;
	private static final int B = 2;
	private static final int C = 3;
	/** a card that is not in the lane yet: a new one, or one coming from another lane */
	private static final int X = 9;
	// cards the user does not see
	private static final int H1 = 101;
	private static final int H2 = 102;

	private static final Set<Integer> VISIBLE = ImmutableSet.of(A, B, C, X);

	static Stream<Arguments> positions()
	{
		return Stream.of(
				// what, lane, card, position, expected
				//
				// the user sees all cards: the plain position in the lane
				Arguments.of("all visible: moved down by one", ImmutableList.of(A, B, C), A, 1, ImmutableList.of(B, A, C)),
				Arguments.of("all visible: moved to the top", ImmutableList.of(A, B, C), C, 0, ImmutableList.of(C, A, B)),
				Arguments.of("all visible: moved to the end", ImmutableList.of(A, B, C), A, 2, ImmutableList.of(B, C, A)),
				Arguments.of("all visible: new card in the middle", ImmutableList.of(A, B, C), X, 1, ImmutableList.of(A, X, B, C)),
				Arguments.of("all visible: new card, position MAX_VALUE", ImmutableList.of(A, B, C), X, Integer.MAX_VALUE, ImmutableList.of(A, B, C, X)),
				Arguments.of("all visible: negative position", ImmutableList.of(A, B, C), A, -1, ImmutableList.of(B, C, A)),
				Arguments.of("all visible: position beyond the lane", ImmutableList.of(A, B, C), A, 7, ImmutableList.of(B, C, A)),
				Arguments.of("all visible: the only card of the lane", ImmutableList.of(A), A, 0, ImmutableList.of(A)),
				Arguments.of("new card, empty lane", ImmutableList.of(), X, 0, ImmutableList.of(X)),
				//
				// the user sees part of the lane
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
				Arguments.of("the only visible card of the lane", ImmutableList.of(H1, B, H2), B, 0, ImmutableList.of(H1, H2, B)));
	}

	@ParameterizedTest(name = "{0}: {2} to position {3} in {1}")
	@MethodSource("positions")
	void addCardIdAtPosition(final String what, final List<Integer> laneCardIds, final int cardId, final int position, final List<Integer> expected)
	{
		final BoardDescriptorRepository.LaneCardsSequence lane = new BoardDescriptorRepository.LaneCardsSequence(1, laneCardIds);

		lane.addCardIdAtPosition(cardId, position, VISIBLE);

		assertThat(lane.getCardIds()).as(what).isEqualTo(expected);
	}
}
