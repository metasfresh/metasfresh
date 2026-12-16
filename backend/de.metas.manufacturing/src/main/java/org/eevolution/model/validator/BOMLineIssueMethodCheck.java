package org.eevolution.model.validator;

import de.metas.i18n.AdMessageKey;
import de.metas.i18n.TranslatableStrings;
import org.adempiere.exceptions.AdempiereException;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;

import javax.annotation.Nullable;

/** The rule "which issue method suits which component type", shared by the BOM line and the manufacturing order line interceptors. */
final class BOMLineIssueMethodCheck
{
	private static final AdMessageKey MSG_IssueMethodNotAllowedForComponentType = AdMessageKey.of("org.eevolution.model.validator.PP_Product_BOMLine.IssueMethodNotAllowedForComponentType");

	private BOMLineIssueMethodCheck() {}

	/**
	 * @param issueMethodCode   {@code IssueMethod} column value, null is allowed (no issue method chosen)
	 * @param componentTypeCode {@code ComponentType} column value
	 * @throws AdempiereException if the issue method is not allowed for the component type
	 */
	static void assertAllowedForComponentType(@Nullable final String issueMethodCode, @Nullable final String componentTypeCode)
	{
		final BOMComponentIssueMethod issueMethod = BOMComponentIssueMethod.ofNullableCode(issueMethodCode);
		final BOMComponentType componentType = componentTypeCode != null ? BOMComponentType.ofCode(componentTypeCode) : null;
		if (issueMethod == null || componentType == null || issueMethod.isAllowedFor(componentType))
		{
			return;
		}

		throw new AdempiereException(MSG_IssueMethodNotAllowedForComponentType,
				TranslatableStrings.adRefList(BOMComponentIssueMethod.AD_REFERENCE_ID, issueMethod.getCode()),
				TranslatableStrings.adRefList(BOMComponentType.AD_REFERENCE_ID, componentType.getCode()),
				TranslatableStrings.adRefList(BOMComponentIssueMethod.AD_REFERENCE_ID, BOMComponentIssueMethod.ReceiveAsIssued.getCode()),
				TranslatableStrings.adRefList(BOMComponentIssueMethod.AD_REFERENCE_ID, BOMComponentIssueMethod.IssueOnlyForReceived.getCode()));
	}
}
