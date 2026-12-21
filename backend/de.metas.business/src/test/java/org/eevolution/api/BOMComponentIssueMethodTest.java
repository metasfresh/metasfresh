package org.eevolution.api;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Arrays;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class BOMComponentIssueMethodTest
{
	private static boolean isReceipt(final BOMComponentType type)
	{
		return type == BOMComponentType.CoProduct || type == BOMComponentType.ByProduct;
	}

	private static boolean expectedAllowed(final BOMComponentIssueMethod method, final BOMComponentType type)
	{
		switch (method)
		{
			case ReceiveAsIssued:
				return isReceipt(type);
			case IssueOnlyForReceived:
				return !isReceipt(type);
			default:
				return true;
		}
	}

	static Stream<Arguments> allCombinations()
	{
		return Arrays.stream(BOMComponentIssueMethod.values())
				.flatMap(method -> Arrays.stream(BOMComponentType.values()).map(type -> Arguments.of(method, type)));
	}

	@ParameterizedTest
	@MethodSource("allCombinations")
	void isAllowedFor(final BOMComponentIssueMethod method, final BOMComponentType type)
	{
		assertThat(method.isAllowedFor(type))
				.as("%s on %s", method, type)
				.isEqualTo(expectedAllowed(method, type));
	}

	@Test
	void ofCode_R_isReceiveAsIssued()
	{
		assertThat(BOMComponentIssueMethod.ofCode("R")).isEqualTo(BOMComponentIssueMethod.ReceiveAsIssued);
		assertThat(BOMComponentIssueMethod.ReceiveAsIssued.isReceiveAsIssued()).isTrue();
		assertThat(BOMComponentIssueMethod.Issue.isReceiveAsIssued()).isFalse();
	}

	@Test
	void allowedCombinationsOfTheTwoRestrictedMethods()
	{
		assertThat(BOMComponentIssueMethod.ReceiveAsIssued.isAllowedFor(BOMComponentType.CoProduct)).isTrue();
		assertThat(BOMComponentIssueMethod.ReceiveAsIssued.isAllowedFor(BOMComponentType.Component)).isFalse();
		assertThat(BOMComponentIssueMethod.IssueOnlyForReceived.isAllowedFor(BOMComponentType.ByProduct)).isFalse();
		assertThat(BOMComponentIssueMethod.IssueOnlyForReceived.isAllowedFor(BOMComponentType.Packing)).isTrue();
	}
}
