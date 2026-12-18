/*
 * #%L
 * de.metas.business
 * %%
 * Copyright (C) 2020 metas GmbH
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

package org.eevolution.api;

import de.metas.i18n.AdMessageKey;
import de.metas.i18n.TranslatableStrings;
import de.metas.util.lang.ReferenceListAwareEnum;
import de.metas.util.lang.ReferenceListAwareEnums;
import de.metas.util.lang.ReferenceListAwareEnums.ValuesIndex;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.eevolution.model.X_PP_Product_BOMLine;

import javax.annotation.Nullable;
import java.util.Optional;

@RequiredArgsConstructor
public enum BOMComponentIssueMethod implements ReferenceListAwareEnum
{
	Issue(X_PP_Product_BOMLine.ISSUEMETHOD_Issue),
	Backflush(X_PP_Product_BOMLine.ISSUEMETHOD_Backflush),
	FloorStock(X_PP_Product_BOMLine.ISSUEMETHOD_FloorStock),
	IssueOnlyForReceived(X_PP_Product_BOMLine.ISSUEMETHOD_IssueOnlyForReceived),
	ReceiveAsIssued(X_PP_Product_BOMLine.ISSUEMETHOD_ReceiveAsIssued);

	public static final int AD_REFERENCE_ID = X_PP_Product_BOMLine.ISSUEMETHOD_AD_Reference_ID;

	private static final AdMessageKey MSG_IssueMethodNotAllowedForComponentType = AdMessageKey.of("org.eevolution.api.BOMComponentIssueMethod.IssueMethodNotAllowedForComponentType");

	private static final ValuesIndex<BOMComponentIssueMethod> index = ReferenceListAwareEnums.index(values());

	@Getter private final String code;

	@Nullable
	public static String toCodeOrNull(final BOMComponentIssueMethod type)
	{
		return type != null ? type.getCode() : null;
	}

	public static BOMComponentIssueMethod ofCode(@NonNull final String code)
	{
		return index.ofCode(code);
	}

	@Nullable
	public static BOMComponentIssueMethod ofNullableCode(@Nullable final String code)
	{
		return index.ofNullableCode(code);
	}

	public static Optional<BOMComponentIssueMethod> optionalOfCode(@Nullable final String code)
	{
		return Optional.ofNullable(ofNullableCode(code));
	}

	public boolean isIssueOnlyForReceived() {return this == IssueOnlyForReceived;}

	public boolean isReceiveAsIssued() {return this == ReceiveAsIssued;}

	/**
	 * @param issueMethodCode {@code IssueMethod} column value, null is allowed (no issue method chosen)
	 * @return true if the code is the one of "Receive as issued"
	 */
	public static boolean isReceiveAsIssued(@Nullable final String issueMethodCode)
	{
		final BOMComponentIssueMethod issueMethod = ofNullableCode(issueMethodCode);
		return issueMethod != null && issueMethod.isReceiveAsIssued();
	}

	/**
	 * @return whether a BOM line of the given component type may carry this issue method:
	 * "Receive as issued" only on co-/by-products, "Issue only for what was received" on everything but co-/by-products,
	 * all other methods on every type.
	 */
	public boolean isAllowedFor(@NonNull final BOMComponentType componentType)
	{
		if (this == ReceiveAsIssued)
		{
			return componentType.isByOrCoProduct();
		}
		else if (this == IssueOnlyForReceived)
		{
			return !componentType.isByOrCoProduct();
		}
		else
		{
			return true;
		}
	}

	/**
	 * @param issueMethodCode   {@code IssueMethod} column value, null is allowed (no issue method chosen)
	 * @param componentTypeCode {@code ComponentType} column value, null is allowed
	 * @throws AdempiereException if the issue method is not allowed for the component type, see {@link #isAllowedFor(BOMComponentType)}
	 */
	public static void assertAllowedForComponentType(@Nullable final String issueMethodCode, @Nullable final String componentTypeCode)
	{
		final BOMComponentIssueMethod issueMethod = ofNullableCode(issueMethodCode);
		final BOMComponentType componentType = componentTypeCode != null ? BOMComponentType.ofCode(componentTypeCode) : null;
		if (issueMethod == null || componentType == null || issueMethod.isAllowedFor(componentType))
		{
			return;
		}

		throw new AdempiereException(MSG_IssueMethodNotAllowedForComponentType,
				TranslatableStrings.adRefList(AD_REFERENCE_ID, issueMethod.getCode()),
				TranslatableStrings.adRefList(BOMComponentType.AD_REFERENCE_ID, componentType.getCode()),
				TranslatableStrings.adRefList(AD_REFERENCE_ID, ReceiveAsIssued.getCode()),
				TranslatableStrings.adRefList(AD_REFERENCE_ID, IssueOnlyForReceived.getCode()));
	}
}
