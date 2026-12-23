package de.metas.frontend_testing.masterdata.product;

import com.google.common.collect.ImmutableList;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner_product.BPartnerProductQuery;
import de.metas.bpartner_product.CreateBPartnerProductRequest;
import de.metas.common.util.CoalesceUtil;
import de.metas.acct.api.AcctSchema;
import de.metas.acct.api.IAcctSchemaDAO;
import de.metas.costing.CostAmount;
import de.metas.costing.CostingMethod;
import de.metas.costing.CurrentCostQuery;
import de.metas.costing.CurrentCost;
import de.metas.costing.ICurrentCostsRepository;
import de.metas.document.DocBaseType;
import de.metas.document.DocTypeId;
import de.metas.document.DocTypeQuery;
import de.metas.document.IDocTypeDAO;
import de.metas.document.engine.IDocument;
import de.metas.document.engine.IDocumentBL;
import de.metas.frontend_testing.masterdata.Identifier;
import de.metas.frontend_testing.masterdata.MasterdataContext;
import de.metas.gs1.GTIN;
import de.metas.gs1.ean13.EAN13;
import de.metas.gs1.ean13.EAN13ProductCode;
import de.metas.logging.LogManager;
import de.metas.organization.OrgId;
import de.metas.pricing.InvoicableQtyBasedOn;
import de.metas.pricing.PriceListVersionId;
import de.metas.product.IProductBL;
import de.metas.product.ProductCategoryId;
import de.metas.product.ProductId;
import de.metas.product.ProductRepository;
import de.metas.product.ProductType;
import de.metas.tax.api.ITaxBL;
import de.metas.tax.api.TaxCategoryId;
import de.metas.uom.CreateUOMConversionRequest;
import de.metas.uom.IUOMConversionDAO;
import de.metas.uom.IUOMDAO;
import de.metas.uom.UomId;
import de.metas.util.InSetPredicate;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.Builder;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.compiere.model.I_M_AttributeSet;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_ProductPrice;
import org.compiere.util.TimeUtil;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.BOMType;
import org.eevolution.api.BOMUse;
import org.eevolution.api.ProductBOMId;
import org.eevolution.api.ProductBOMVersionsId;
import org.eevolution.model.I_PP_Product_BOM;
import org.eevolution.model.I_PP_Product_BOMLine;
import org.eevolution.model.I_PP_Product_BOMVersions;
import org.eevolution.model.X_PP_Product_BOM;
import org.eevolution.model.X_PP_Product_BOMLine;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.newInstanceOutOfTrx;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;

@Builder
public class CreateProductCommand
{
	@NonNull private static final Logger logger = LogManager.getLogger(CreateProductCommand.class);
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final LotNoSequenceRepository lotNoSequenceRepository = new LotNoSequenceRepository();
	@NonNull private final IProductBL productBL = Services.get(IProductBL.class);
	@NonNull private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	@NonNull private final IUOMConversionDAO uomConversionDAO = Services.get(IUOMConversionDAO.class);
	@NonNull private final ITaxBL taxBL = Services.get(ITaxBL.class);
	@NonNull private final IDocTypeDAO docTypeDAO = Services.get(IDocTypeDAO.class);
	@NonNull private final IDocumentBL documentBL = Services.get(IDocumentBL.class);
	@NonNull private final IAcctSchemaDAO acctSchemaDAO = Services.get(IAcctSchemaDAO.class);
	@NonNull private final ProductRepository productRepository; // for C_BPartner_Product
	@NonNull private final ICurrentCostsRepository currentCostsRepository; // for isSkipDefaultCosts

	@NonNull private final MasterdataContext context;
	@NonNull private final JsonCreateProductRequest request;

	@NonNull private final Identifier identifier;
	@NonNull private final OrgId orgId = MasterdataContext.ORG_ID;

	public JsonCreateProductResponse execute()
	{
		final I_M_Product productRecord = createProduct();
		final ProductId productId = ProductId.ofRepoId(productRecord.getM_Product_ID());
		final UomId productUomId = UomId.ofRepoId(productRecord.getC_UOM_ID());

		createUOMConversions(productId);
		createPrices(productId, productUomId);
		createBPartnerProducts(productId);
		createBOM(productRecord);
		deleteDefaultCostsIfRequested(productRecord);
		setCurrentCostPriceIfRequested(productRecord);

		return JsonCreateProductResponse.builder()
				.id(ProductId.ofRepoId(productRecord.getM_Product_ID()))
				.productCode(productRecord.getValue())
				.productName(productRecord.getName())
				.gtin(GTIN.ofNullableString(productRecord.getGTIN()))
				.ean13ProductCode(EAN13ProductCode.ofNullableString(productRecord.getEAN13_ProductCode()))
				.build();
	}

	private I_M_Product createProduct()
	{
		renamePreviousEAN13ProductCodes();

		final String value = generateValue();

		final I_M_Product productRecord = newInstanceOutOfTrx(I_M_Product.class);
		final UomId productUomId = Optional.ofNullable(request.getUom()).map(uomDAO::getUomIdByX12DE355).orElse(UomId.EACH);

		productRecord.setAD_Org_ID(orgId.getRepoId());
		productRecord.setValue(value);

		// Allow custom name separate from value (max 600 chars - very generous)
		final String customName = org.apache.commons.lang3.StringUtils.trimToNull(request.getName());
		if (customName != null && customName.length() > 600)
		{
			throw new AdempiereException("product name must not exceed 600 characters (got: " + customName.length() + ")");
		}
		final String name = customName != null ? customName : value;
		productRecord.setName(name);
		productRecord.setGTIN(request.getGtin() != null ? request.getGtin().getAsString() : null);
		productRecord.setEAN13_ProductCode(request.getEan13ProductCode() != null ? request.getEan13ProductCode().getAsString() : null);
		productRecord.setC_UOM_ID(productUomId.getRepoId());
		final ProductType productType = resolveProductType(request.getType());
		productRecord.setProductType(productType.getCode());
		// Explicit request override wins; otherwise Items are stocked, non-items are not.
		final Boolean explicitIsStocked = request.getIsStocked();
		productRecord.setIsStocked(explicitIsStocked != null ? explicitIsStocked : productType.isItem());
		final Boolean isSelfPacked = request.getIsSelfPacked();
		if (isSelfPacked != null)
		{
			productRecord.setIsSelfPacked(isSelfPacked);
		}
		final Boolean isSerialNoPicked = request.getIsSerialNoPicked();
		if (isSerialNoPicked != null)
		{
			productRecord.setIsSerialNoPicked(isSerialNoPicked);
		}
		productRecord.setM_Product_Category_ID(resolveProductCategoryId().getRepoId());
		if (request.getWeightNet() != null)
		{
			productRecord.setWeight(request.getWeightNet());
		}
		productRecord.setIsSold(CoalesceUtil.coalesceNotNull(request.getIsSold(), true));
		productRecord.setIsPurchased(CoalesceUtil.coalesceNotNull(request.getIsPurchased(), true));
		if (request.getGuaranteeDaysMin() != null)
		{
			productRecord.setGuaranteeDaysMin(request.getGuaranteeDaysMin());
		}

		// Set M_AttributeSet_ID if attributeSetName is provided
		final String attributeSetName = StringUtils.trimBlankToNull(request.getAttributeSetName());
		if (attributeSetName != null)
		{
			final I_M_AttributeSet attributeSet = queryBL.createQueryBuilder(I_M_AttributeSet.class)
					.addEqualsFilter(I_M_AttributeSet.COLUMNNAME_Name, attributeSetName)
					.addOnlyActiveRecordsFilter()
					.create()
					.firstOnly(I_M_AttributeSet.class);

			if (attributeSet == null)
			{
				throw new AdempiereException("M_AttributeSet with name `" + attributeSetName + "` not found");
			}

			productRecord.setM_AttributeSet_ID(attributeSet.getM_AttributeSet_ID());
			logger.info("Set M_AttributeSet_ID={} (name={}) for product {}", attributeSet.getM_AttributeSet_ID(), attributeSetName, productRecord.getValue());
		}

		if (request.getGuaranteeDaysMin() != null)
		{
			productRecord.setGuaranteeDaysMin(request.getGuaranteeDaysMin());
		}
		if (request.getBestBeforeDays() != null)
		{
			productRecord.setBestBeforeDays(request.getBestBeforeDays());
		}
		if (request.getCoProductCostDistributionPercent() != null)
		{
			productRecord.setCoProductCostDistributionPercent(request.getCoProductCostDistributionPercent());
		}
		InterfaceWrapperHelper.saveRecord(productRecord);

		final ProductId productId = ProductId.ofRepoId(productRecord.getM_Product_ID());
		context.putIdentifier(identifier, productId);

		return productRecord;
	}

	/**
	 * Resolves the product's category: the per-run {@link JsonCreateProductRequest#getProductCategory()} when the
	 * request names one (looked up from the context, which the {@code productCategories} section populated), else the
	 * shared {@link MasterdataContext#PRODUCT_CATEGORY_STANDARD_ID} default (backward-compatible for every product
	 * that omits it).
	 */
	private ProductCategoryId resolveProductCategoryId()
	{
		final Identifier productCategory = request.getProductCategory();
		if (productCategory != null)
		{
			return context.getId(productCategory, ProductCategoryId.class);
		}
		return MasterdataContext.PRODUCT_CATEGORY_STANDARD_ID;
	}

	private String generateValue()
	{
		// Use custom value if provided (no timestamp, max 255 chars)
		final String customValue = org.apache.commons.lang3.StringUtils.trimToNull(request.getValue());
		if (customValue != null)
		{
			if (customValue.length() > 255)
			{
				throw new AdempiereException("product value must not exceed 255 characters (got: " + customValue.length() + ")");
			}
			return customValue;
		}

		// or Use valuePrefix with timestamp
		final String valuePrefix = StringUtils.trimBlankToNull(request.getValuePrefix());
		final JsonCreateProductRequest.RandomValueSpec randomValueSpec = request.getRandomValue();
		if (valuePrefix != null && randomValueSpec != null)
		{
			throw new AdempiereException("Cannot specify both valuePrefix and randomValue");
		}

		if (valuePrefix != null)
		{
			return Identifier.ofString(valuePrefix).toUniqueString();
		}
		else if (randomValueSpec != null)
		{
			return newRandom(randomValueSpec).next();
		}
		else
		{
			// or use Default timestamp-based
			return identifier.toUniqueString();
		}
	}

	private RandomProductValueGenerator newRandom(@NonNull final JsonCreateProductRequest.RandomValueSpec randomValueSpec)
	{
		return RandomProductValueGenerator.builder()
				.size(randomValueSpec.getSize())
				.isIncludeLetters(randomValueSpec.isIncludeLetters())
				.isIncludeDigits(randomValueSpec.isIncludeDigits())
				.validPredicate(randomValue -> !productBL.isExistingValue(randomValue, ClientId.METASFRESH))
				.build();
	}

	private void createUOMConversions(@NonNull final ProductId productId)
	{
		final List<JsonCreateProductRequest.UOMConversion> uomConversions = request.getUomConversions();
		if (uomConversions == null || uomConversions.isEmpty())
		{
			return;
		}

		uomConversions.forEach(uomConversion -> createUOMConversion(uomConversion, productId));
	}

	private void createUOMConversion(final JsonCreateProductRequest.UOMConversion uomConversion, final ProductId productId)
	{
		final UomId fromUomId = uomDAO.getUomIdByX12DE355(uomConversion.getFrom());
		final UomId toUomId = uomDAO.getUomIdByX12DE355(uomConversion.getTo());
		final BigDecimal fromToMultiplier = uomConversion.getMultiplyRate();
		final boolean isCatchUomForProduct = uomConversion.isCatchUOMForProduct();

		final CreateUOMConversionRequest uomConversionRequest = CreateUOMConversionRequest.builder()
				.productId(productId)
				.fromUomId(fromUomId)
				.toUomId(toUomId)
				.fromToMultiplier(fromToMultiplier)
				.catchUOMForProduct(isCatchUomForProduct)
				.build();

		uomConversionDAO.createUOMConversion(uomConversionRequest);
	}

	private void createPrices(@NonNull final ProductId productId, @NonNull final UomId productUomId)
	{
		final List<JsonCreateProductRequest.Price> prices = extractEffectivePricesRequest(request);
		prices.forEach(price -> createPrice(price, productId, productUomId));
	}

	@NonNull
	private static List<JsonCreateProductRequest.Price> extractEffectivePricesRequest(@NonNull final JsonCreateProductRequest request)
	{
		final List<JsonCreateProductRequest.Price> prices = request.getPrices();
		if (prices != null)
		{
			return prices;
		}

		if (request.getPrice() != null)
		{
			return ImmutableList.of(
					JsonCreateProductRequest.Price.builder()
							.price(request.getPrice())
							.build()
			);
		}

		return ImmutableList.of();
	}

	private void createPrice(final JsonCreateProductRequest.Price priceRequest, @NonNull final ProductId productId, @NonNull final UomId productUomId)
	{
		final BigDecimal priceStd = priceRequest.getPrice();
		final UomId uomId = Optional.ofNullable(priceRequest.getUom()).map(uomDAO::getUomIdByX12DE355).orElse(productUomId);
		final PriceListVersionId priceListVersionId = context.getIdOfType(PriceListVersionId.class);
		final InvoicableQtyBasedOn invoicableQtyBasedOn = priceRequest.getInvoicableQtyBasedOn() != null ? priceRequest.getInvoicableQtyBasedOn() : InvoicableQtyBasedOn.NominalWeight;

		final I_M_ProductPrice productPrice = InterfaceWrapperHelper.newInstance(I_M_ProductPrice.class);
		productPrice.setIsActive(true);
		productPrice.setM_PriceList_Version_ID(priceListVersionId.getRepoId());
		productPrice.setM_Product_ID(productId.getRepoId());
		productPrice.setC_UOM_ID(uomId.getRepoId());
		productPrice.setPriceStd(priceStd);
		productPrice.setC_TaxCategory_ID(getTaxCategoryId(priceRequest.getTaxCategory()).getRepoId());
		productPrice.setInvoicableQtyBasedOn(invoicableQtyBasedOn.getCode());
		saveRecord(productPrice);
	}

	private TaxCategoryId getTaxCategoryId(@Nullable final String requestedInternalName)
	{
		final String taxCategoryInternalName = requestedInternalName != null ? requestedInternalName : MasterdataContext.DEFAULT_TaxCategory_InternalName;
		return taxBL.getTaxCategoryIdByInternalName(taxCategoryInternalName)
				.orElseThrow(() -> new AdempiereException("Missing C_TaxCategory for internalName `" + taxCategoryInternalName + "`"));
	}

	private void createBPartnerProducts(@NonNull final ProductId productId)
	{
		final List<JsonCreateProductRequest.BPartner> bpartners = request.getBpartners();
		if (bpartners == null || bpartners.isEmpty())
		{
			return;
		}

		bpartners.forEach(bpartner -> createBPartnerProduct(bpartner, productId));
	}

	private void createBPartnerProduct(@NonNull final JsonCreateProductRequest.BPartner bpartner, @NonNull final ProductId productId)
	{
		final BPartnerId bpartnerId = context.getId(bpartner.getBpartner(), BPartnerId.class);
		final EAN13 ean13 = bpartner.getEan13();

		//
		// Make sure there are no previous C_BPartner_Products with the same EAN13 because that will fail our tests
		if (ean13 != null)
		{
			productRepository.updateBPartnerProductsByQuery(
					BPartnerProductQuery.builder().cuEANs(InSetPredicate.only(ean13)).build(),
					bpartnerProduct -> {
						logger.info("Updating CU EAN of bpartner product {} to null", bpartnerProduct);
						return bpartnerProduct.toBuilder().cuEAN(null).build();
					}
			);
		}

		productRepository.createBPartnerProduct(CreateBPartnerProductRequest.builder()
				.productId(productId)
				.bPartnerId(bpartnerId)
				.usedForCustomer(true)
				.cuEAN(ean13 != null ? ean13.getAsString() : null)
				.shelfLifeMinDays(bpartner.getShelfLifeMinDays())
				.build());
	}

	private void createBOM(@NonNull final I_M_Product productRecord)
	{
		final JsonCreateProductRequest.BOM bom = request.getBom();
		if (bom == null)
		{
			return;
		}

		final List<JsonCreateProductRequest.BOMLine> bomLines = bom.getLines();
		if (bomLines.isEmpty())
		{
			throw new AdempiereException("BOM must have at least one line");
		}

		final I_PP_Product_BOM bomRecord = createPP_Product_BOM(productRecord);
		bomLines.forEach(bomLine -> createPP_Product_BOMLine(bomLine, bomRecord));
		bomRecord.setDocAction(IDocument.ACTION_Complete);
		documentBL.processEx(bomRecord, IDocument.ACTION_Complete, IDocument.STATUS_Completed);

		productRecord.setIsBOM(true);
		productRecord.setIsVerified(true);
		saveRecord(productRecord);
	}

	private I_PP_Product_BOM createPP_Product_BOM(@NonNull final I_M_Product productRecord)
	{
		final ProductBOMVersionsId bomVersionsId = createPP_Product_BOMVersions(productRecord);

		final I_PP_Product_BOM bomRecord = newInstance(I_PP_Product_BOM.class);

		bomRecord.setM_Product_ID(productRecord.getM_Product_ID());
		bomRecord.setC_UOM_ID(productRecord.getC_UOM_ID());
		bomRecord.setValue(productRecord.getValue());
		bomRecord.setName(productRecord.getName());
		bomRecord.setBOMType(BOMType.CurrentActive.getCode());
		bomRecord.setBOMUse(BOMUse.Manufacturing.getCode());
		bomRecord.setValidFrom(TimeUtil.asTimestamp(MasterdataContext.DEFAULT_ValidFrom));
		bomRecord.setPP_Product_BOMVersions_ID(bomVersionsId.getRepoId());
		bomRecord.setC_DocType_ID(getBOMDocTypeId().getRepoId());
		bomRecord.setDateDoc(TimeUtil.asTimestamp(Instant.now()));
		bomRecord.setDocStatus(X_PP_Product_BOM.DOCSTATUS_Drafted);
		final JsonCreateProductRequest.LotNoSequence lotNoSequence = request.getBom() != null ? request.getBom().getLotNoSequence() : null;
		if (lotNoSequence != null)
		{
			bomRecord.setLotNo_Sequence_ID(lotNoSequenceRepository.create(lotNoSequence, productRecord.getValue()).getRepoId());
		}
		if (request.getBom() != null && request.getBom().isSerialNoSequence())
		{
			bomRecord.setSerialNo_Sequence_ID(lotNoSequenceRepository.createSerialNoSequence(productRecord.getValue()).getRepoId());
		}
		saveRecord(bomRecord);
		return bomRecord;
	}

	private ProductBOMVersionsId createPP_Product_BOMVersions(@NonNull final I_M_Product productRecord)
	{
		final I_PP_Product_BOMVersions record = newInstance(I_PP_Product_BOMVersions.class);
		record.setM_Product_ID(productRecord.getM_Product_ID());
		record.setName(productRecord.getName());

		saveRecord(record);
		final ProductBOMVersionsId bomVersionsId = ProductBOMVersionsId.ofRepoId(record.getPP_Product_BOMVersions_ID());
		context.putIdentifier(identifier, bomVersionsId);

		return bomVersionsId;
	}

	private DocTypeId getBOMDocTypeId()
	{
		return docTypeDAO.getDocTypeId(DocTypeQuery.builder()
				.docBaseType(DocBaseType.BillOfMaterialVersion)
				.clientAndOrgId(MasterdataContext.CLIENT_ID, orgId)
				.build());
	}

	private void createPP_Product_BOMLine(final JsonCreateProductRequest.BOMLine line, final I_PP_Product_BOM bomRecord)
	{
		final ProductBOMId bomId = ProductBOMId.ofRepoId(bomRecord.getPP_Product_BOM_ID());
		final ProductId lineProductId = context.getId(line.getProduct(), ProductId.class);
		final BOMComponentType componentType = line.getComponentType() != null ? line.getComponentType() : BOMComponentType.Component;

		final I_PP_Product_BOMLine lineRecord = newInstance(I_PP_Product_BOMLine.class);
		lineRecord.setPP_Product_BOM_ID(bomId.getRepoId());
		lineRecord.setM_Product_ID(lineProductId.getRepoId());

		final UomId uomId = line.getUom() != null ? uomDAO.getUomIdByX12DE355(line.getUom()) : productBL.getStockUOMId(lineProductId);
		lineRecord.setC_UOM_ID(uomId.getRepoId());

		lineRecord.setComponentType(componentType.getCode());
		lineRecord.setVariantGroup(line.getVariantGroup());
		lineRecord.setValidFrom(bomRecord.getValidFrom());

		// Optionally set Issue Method if provided by test data (e.g., IssueOnlyForReceived)
		final BOMComponentIssueMethod issueMethod = line.getIssueMethod();
		if (issueMethod != null)
		{
			lineRecord.setIssueMethod(issueMethod.getCode());
		}

		if (line.isPercentage())
		{
			lineRecord.setIsQtyPercentage(true);
			lineRecord.setQtyBatch(line.getQty());
		}
		else
		{
			lineRecord.setIsQtyPercentage(false);
			lineRecord.setQtyBOM(line.getQty());
		}

		if (line.getPickingInstruction() != null)
		{
			lineRecord.setPickingInstruction(line.getPickingInstruction());
		}

		if (line.getIssuingTolerancePerc() != null)
		{
			lineRecord.setIsEnforceIssuingTolerance(true);
			lineRecord.setIssuingTolerance_ValueType(X_PP_Product_BOMLine.ISSUINGTOLERANCE_VALUETYPE_Percentage);
			lineRecord.setIssuingTolerance_Perc(line.getIssuingTolerancePerc());
		}

		saveRecord(lineRecord);
	}

	/**
	 * Map the request's {@code type} field to a {@link ProductType}.
	 * Accepts both the enum name ({@code "Item"}, {@code "Service"}, …) and the AD ref-list code
	 * ({@code "I"}, {@code "S"}, …). Falls back to {@link ProductType#Item} when {@code null}/blank.
	 */
	private static ProductType resolveProductType(@Nullable final String requestType)
	{
		final String trimmed = StringUtils.trimBlankToNull(requestType);
		if (trimmed == null)
		{
			return ProductType.Item;
		}
		// Try enum-name matching first (case-insensitive) — "Item", "Service", "Resource", …
		for (final ProductType candidate : ProductType.values())
		{
			if (candidate.name().equalsIgnoreCase(trimmed))
			{
				return candidate;
			}
		}
		// Fall back to the AD ref-list code ("I", "S", "R", …). ofCode throws when not found,
		// which is the right behaviour for an invalid type — surface it to the caller.
		return ProductType.ofCode(trimmed);
	}

	/**
	 * When the request asks to skip default costs, leaves the product without any {@code M_Cost} row,
	 * like a migrated product. Must run after the last product save, which would create them again.
	 */
	private void deleteDefaultCostsIfRequested(@NonNull final I_M_Product productRecord)
	{
		if (!Boolean.TRUE.equals(request.getIsSkipDefaultCosts()))
		{
			return;
		}

		currentCostsRepository.deleteForProduct(productRecord);
		logger.info("Deleted default M_Cost rows for product {} (isSkipDefaultCosts=true)", productRecord.getValue());
	}

	/**
	 * Sets {@code M_Cost.CurrentCostPrice} of the costing-method element of every accounting schema, so that
	 * a spec can give a finished good the cost it has on a real instance (e.g. to test the settlement of a production
	 * order against its WIP). Creates the {@code M_Cost} rows first when the product save did not, so the price
	 * cannot be silently dropped.
	 */
	private void setCurrentCostPriceIfRequested(@NonNull final I_M_Product productRecord)
	{
		final BigDecimal currentCostPrice = request.getCurrentCostPrice();
		if (currentCostPrice == null)
		{
			return;
		}

		final ClientId clientId = ClientId.ofRepoId(productRecord.getAD_Client_ID());
		final ProductId productId = ProductId.ofRepoId(productRecord.getM_Product_ID());

		final List<AcctSchema> acctSchemas = acctSchemaDAO.getAllByClient(clientId);
		if (acctSchemas.isEmpty())
		{
			throw new AdempiereException("No accounting schema found for " + clientId + ", so currentCostPrice cannot be set");
		}

		for (final AcctSchema acctSchema : acctSchemas)
		{
			final CostingMethod costingMethod = acctSchema.getCosting().getCostingMethod();
			final CurrentCostQuery query = CurrentCostQuery.builder().productId(productId).acctSchemaId(acctSchema.getId()).build();

			List<CurrentCost> currentCosts = filterByCostingMethod(currentCostsRepository.list(query), costingMethod);
			if (currentCosts.isEmpty())
			{
				currentCostsRepository.createDefaultProductCosts(productRecord);
				currentCosts = filterByCostingMethod(currentCostsRepository.list(query), costingMethod);
			}
			if (currentCosts.isEmpty())
			{
				throw new AdempiereException("No M_Cost of costing method " + costingMethod + " found for product " + productRecord.getValue() + " and " + acctSchema.getId()
						+ ", so currentCostPrice cannot be set");
			}

			for (final CurrentCost currentCost : currentCosts)
			{
				currentCost.setOwnCostPrice(CostAmount.of(currentCostPrice, currentCost.getCurrencyId()));
				currentCostsRepository.save(currentCost);
			}
		}
		logger.info("Set M_Cost.CurrentCostPrice={} for product {}", currentCostPrice, productRecord.getValue());
	}

	private static List<CurrentCost> filterByCostingMethod(@NonNull final List<CurrentCost> currentCosts, @NonNull final CostingMethod costingMethod)
	{
		return currentCosts.stream()
				.filter(currentCost -> currentCost.getCostElement().isMaterialCostingMethod(costingMethod))
				.collect(ImmutableList.toImmutableList());
	}

	private void renamePreviousEAN13ProductCodes()
	{
		final EAN13ProductCode ean13ProductCode = request.getEan13ProductCode();
		if (ean13ProductCode == null)
		{
			return;
		}

		queryBL.createQueryBuilder(I_M_Product.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Product.COLUMNNAME_EAN13_ProductCode, ean13ProductCode.getAsString())
				.create()
				.forEach(record -> {
					final String ean13ProductCode_before = record.getEAN13_ProductCode();
					final String ean13ProductCode_after = "old" + ean13ProductCode_before;
					record.setEAN13_ProductCode(ean13ProductCode_after);
					InterfaceWrapperHelper.saveRecord(record);
					logger.info("Updated {}: changed EAN13_ProductCode from {} to {}", record, ean13ProductCode_before, ean13ProductCode_after);
				});
	}

}
