package de.metas.frontend_testing.masterdata.hu;

import com.google.common.collect.ImmutableList;
import de.metas.frontend_testing.masterdata.Identifier;
import de.metas.gs1.ean13.EAN13;
import de.metas.util.Check;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;
import org.adempiere.mm.attributes.AttributeCode;

import javax.annotation.Nullable;
import java.util.List;
import java.math.BigDecimal;
import java.util.List;

@Value
@Builder
@Jacksonized
public class JsonPackingInstructionsRequest
{
	//
	// CU (VHU)
	boolean cu;

	//
	// TU
	@Nullable Identifier tu;
	@Nullable Identifier product;
	@Nullable BigDecimal qtyCUsPerTU;
	@Nullable EAN13 tu_ean;

	/**
	 * When true, the TU's material item gets, next to the regular capacity row for {@link #product}, a second
	 * {@code M_HU_PI_Item_Product} with no product ({@code M_Product_ID} null) and {@code IsAllowAnyProduct=N}.
	 * The {@code M_HU_PI_Item_Product} model interceptor accepts such a row, and it occurs in real master data.
	 * Requires {@link #tu}.
	 */
	boolean tuProductlessItemProduct;

	//
	// LU
	@Nullable Identifier lu;
	int qtyTUsPerLU;

	/**
	 * Optional product of the LU->TU item ({@link #qtyTUsPerLU}): the item is then bound to that product
	 * ({@code M_HU_PI_Item.M_Product_ID}) instead of being generic, so the LU has no generic item. Requires {@link #lu}.
	 */
	@Nullable Identifier luProduct;

	/**
	 * When true, an {@code M_HU_PI_Attribute} for the {@code SSCC18} attribute is added to the LU packing instruction version,
	 * so that LUs built from it carry an SSCC18. Requires {@link #lu}.
	 */
	boolean luSSCC18;

	/**
	 * Optional extra LU->TU items of the same LU packing instruction, each bound to a product
	 * ({@code M_HU_PI_Item.M_Product_ID}), e.g. {@code additionalLUItems: [{product: "XY", qtyTUsPerLU: 40}]}.
	 * They include the same TU packing instruction as the generic item ({@link #qtyTUsPerLU}). Requires {@link #lu}.
	 */
	@Builder.Default
	List<AdditionalLUItem> additionalLUItems = ImmutableList.of();

	//
	// GRAI mapping
	/**
	 * When true, a random canonical GRAI is generated and an {@code M_HU_PI_GRAI} row is created
	 * mapping that GRAI's (companyPrefix, assetType) to the TU packing instruction created by this command.
	 * The generated scannable GRAI is returned via {@link JsonPackingInstructionsResponse#getGrai()}.
	 */
	boolean graiMapping;

	/**
	 * Optional fixed override for the generated GRAI's {@code (companyPrefix, assetType)} pair — e.g. to build
	 * a Migros returnable-asset GRAI ({@code companyPrefix=7613204, assetType=00307}, see
	 * {@code de.metas.handlingunits.grai.DummyGRAITemplate}) mapped to this TU for the PO-reference-gate E2E
	 * scenarios, or a company prefix starting with {@code 8003} (the GS1 AI for GRAI) for the canonical-first
	 * parsing E2E. Only used when {@link #graiMapping} is {@code true}; when {@code null} a random pair is
	 * generated (the pre-existing behaviour). Set both or neither.
	 */
	@Nullable String graiCompanyPrefix;
	@Nullable String graiAssetType;

	/**
	 * Binds the LU->TU packing instruction item ({@code M_HU_PI_Item.C_BPartner_ID}) to this partner.
	 * Identifier of a partner created in the same request's {@code bpartners} section.
	 * <p>
	 * LU requests only.
	 */
	@Nullable Identifier bpartner;

	/**
	 * Sets {@code M_HU_PI_Item_Product.IsDefaultForProduct} on the created CU-TU allocation — the
	 * "Standard-Packvorschrift" that gets auto-defaulted onto document lines for this product.
	 * Leaving it out means {@code false}.
	 * <p>
	 * A second {@code createMasterdata} request with the same {@code tu} and {@code product} updates this flag on the existing allocation.
	 * <p>
	 * TU requests only — a {@code cu} request creates no CU-TU allocation, so this has no effect there.
	 */
	boolean isDefaultForProduct;
	/**
	 * Sets {@code M_HU_PI.IsDefaultForPicking} on the created TU packing instruction. TU requests only.
	 */
	boolean isDefaultForPicking;

	/**
	 * Points the product's existing product price(s) on the current price list version at the created
	 * CU-TU allocation, i.e. makes the packing instruction one that a price references. Requires the same
	 * request to give that product a price.
	 * <p>
	 * The link is expressed here rather than on the product request because products are created before
	 * packing instructions ({@code CreateMasterdataCommand}), so at price-creation time the packing
	 * instruction does not exist yet.
	 * <p>
	 * TU requests only — a {@code cu} request creates no CU-TU allocation, so this has no effect there.
	 */
	boolean referencedByProductPrice;

	/**
	 * {@code M_Attribute.Value} codes to declare as a writable {@code M_HU_PI_Attribute} slot on the
	 * created TU's {@code M_HU_PI_Version} (mirrors the cucumber step {@code metasfresh contains
	 * M_HU_PI_Attribute:} / {@code M_HU_PI_Attribute_StepDef}). Required for a generic (non-Lot/
	 * Best-before/Production, non-GRAI) attribute submitted at a mobile receive to actually be
	 * stamped onto the produced HU: the apply path's {@code hasAttribute} guard
	 * ({@code ReceiveGoodsCommand#setSubmittedAttributesForReceivedHUs} /
	 * {@code IHUAttributesBL#updateHUAttributeRecursive}) is gated by the HU's OWN
	 * {@code M_HU_PI_Version}'s {@code M_HU_PI_Attribute} rows, NOT by the product's
	 * {@code M_AttributeSet} membership (that membership only gates what the mobile UI *offers* -
	 * see {@code MaterialReceiptActivityHandler}'s {@code editableAttributes} intersection).
	 * <p>
	 * TU requests only - a {@code cu} request has no {@code M_HU_PI_Version} of its own (uses the
	 * system VIRTUAL PI), so this has no effect there.
	 */
	@Nullable List<AttributeCode> attributes;

	/**
	 * {@code M_Attribute.Value} codes to declare as a writable {@code M_HU_PI_Attribute} slot on the
	 * system <b>VIRTUAL</b> CU packing-instruction version ({@code M_HU_PI_ID=101},
	 * {@link de.metas.handlingunits.HuPackingInstructionsVersionId#VIRTUAL}) - the level every loose
	 * CU / VHU actually sits on ({@code HU_UnitType='V'}).
	 * <p>
	 * Use this (instead of {@link #attributes}) when a generic attribute submitted at a mobile receive must
	 * persist on the produced <b>CU/VHU</b> rather than on the TU - so mixed values coexist as distinct
	 * plant HUs, one per value (each inner CU carries its OWN value, never overwritten or merged). This is
	 * the correct level because {@code HUPIAttributesDAO.retrievePIAttributes} resolves a version's slots as
	 * its OWN direct rows plus the TEMPLATE's ({@code M_HU_PI_ID=100}); a TU-version slot therefore never
	 * reaches the inner CU (which is on the VIRTUAL version), while a VIRTUAL-version slot lands the size on
	 * every CU/VHU yet leaves the TU/LU neutral (their slots are direct(TU/LU) + template, neither carrying it).
	 * <p>
	 * Applies to <b>any</b> request (cu or tu): the VIRTUAL PI is a single global system PI, so the slot is
	 * declared once on its current version and reaches every loose CU/VHU - including a bare VHU received onto
	 * the "No Packing Item" virtual target, which has no per-run PI of its own. Idempotent per attribute.
	 */
	@Nullable List<AttributeCode> cuAttributes;

	/**
	 * Packing material (e.g. a crate/pallet product) to attach to the TU's PI version, as an
	 * {@code M_HU_PI_Item} of {@code ItemType = PackingMaterial}. When set, every HU created from
	 * this TU PI carries an {@code M_HU_PackingMaterial}. Not applicable when {@link #cu} is set.
	 */
	@Nullable Identifier tuPackingMaterial;

	public Identifier getTuNotNull() {return Check.assumeNotNull(tu, "tu must be set");}

	public Identifier getProductNotNull() {return Check.assumeNotNull(product, "product must be set");}

	public BigDecimal getQtyCUsPerTUNotNull() {return Check.assumeNotNull(qtyCUsPerTU, "qtyCUsPerTU must be set");}

	@Value
	@Builder
	@Jacksonized
	public static class AdditionalLUItem
	{
		@NonNull Identifier product;
		int qtyTUsPerLU;
	}
}
