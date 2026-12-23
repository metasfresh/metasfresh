package de.metas.product;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.common.util.pair.ImmutablePair;
import de.metas.gs1.ean13.EAN13ProductCode;
import de.metas.gs1.GTIN;
import de.metas.order.compensationGroup.GroupCategoryId;
import de.metas.order.compensationGroup.GroupTemplateId;
import de.metas.organization.OrgId;
import de.metas.util.ISingletonService;
import de.metas.util.lang.ExternalId;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.ad.dao.QueryLimit;
import org.adempiere.service.ClientId;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Product_Category;
import org.jetbrains.annotations.Contract;

import javax.annotation.Nullable;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static de.metas.common.util.CoalesceUtil.coalesceNotNull;
import static de.metas.util.Check.assume;
import static de.metas.util.Check.isEmpty;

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

public interface IProductDAO extends ISingletonService
{
	<T extends I_M_Product> T getById(ProductId productId, Class<T> productClass);

	I_M_Product getById(ProductId productId);

	<T extends I_M_Product> T getByIdInTrx(@NonNull ProductId productId, @NonNull Class<T> productClass);

	I_M_Product getByIdInTrx(@NonNull ProductId productId);

	I_M_Product getById(final int productId);

	List<I_M_Product> getByIds(final Set<ProductId> productIds);

	/**
	 * @return default product category
	 */
	@NonNull
	ProductCategoryId getDefaultProductCategoryId();

	/**
	 * @return All the active products with the given product planning schema selector
	 */
	Set<ImmutablePair<ProductId, OrgId>> retrieveProductsAndOrgsForSchemaSelector(@NonNull ProductPlanningSchemaSelector productPlanningSchemaSelector);

	/**
	 * @return the product of the given <code>org</code> that is mapped to the given <code>product</code> or <code>null</code> if the given product references no mapping, or the mapping is not active
	 * or if there is no pendant in the given <code>org</code>.
	 */
	@Nullable
	ProductId retrieveMappedProductIdOrNull(ProductId productId, OrgId orgId);

	/**
	 * Retrieve all the products from all the organizations that have the same mapping as the given product
	 *
	 * @return list of the products if found, empty list otherwise
	 */
	List<de.metas.product.model.I_M_Product> retrieveAllMappedProducts(I_M_Product product);

	@Nullable
	I_M_Product retrieveProductByValue(String value);

	/**
	 * @deprecated assumes that different AD_Orgs always have different {@code M_Product.Value}s. Better use {@link #retrieveProductIdBy(ProductQuery)}.
	 */
	@Deprecated
	@Nullable
	ProductId retrieveProductIdByValue(String value);

	@Nullable
	ProductId retrieveProductIdBy(ProductQuery query);

	Optional<ProductCategoryId> retrieveProductCategoryIdByCategoryValue(@NonNull String categoryValue);

	Optional<ProductId> getProductIdByBarcode(@NonNull String barcode, @NonNull ClientId clientId);
	
	void clearIndividualMasterDataFromProduct(ProductId productId);

	Optional<ProductId> getProductIdByGTINStrictly(@NonNull GTIN gtin, @NonNull ClientId clientId);

	/**
	 * @return all active products of the given client whose {@link I_M_Product#COLUMNNAME_GTIN} equals the given GTIN exactly, ordered by M_Product_ID.
	 * Unlike {@link #getProductIdByGTINStrictly(GTIN, ClientId)} it never picks one of several products sharing the GTIN.
	 */
	ImmutableSet<ProductId> getProductIdsByGTIN(@NonNull GTIN gtin, @NonNull ClientId clientId);

	/**
	 * @return all active products of the given client whose {@code M_Product.Value} equals the given value exactly, ordered by M_Product_ID.
	 * {@code M_Product.Value} is unique only per organisation, so there can be several (one per organisation); it never picks one of them.
	 */
	ImmutableSet<ProductId> getProductIdsByValue(@NonNull String value, @NonNull ClientId clientId);

	Optional<ProductId> getProductIdByValueStartsWith(@NonNull String valuePrefix, @NonNull ClientId clientId);

	Optional<ProductId> getProductIdByEAN13ProductCode(@NonNull EAN13ProductCode ean13ProductCode, @NonNull ClientId clientId);

	/**
	 * Finds the first active {@link org.compiere.model.I_M_Product} row matching the given barcode value
	 * against {@code GTIN}, {@code EAN13_ProductCode}, or {@code UPC} columns (OR logic).
	 * Ordered by {@code M_Product_ID} ascending; the first row's product is returned.
	 *
	 * @param gtin the GTIN/EAN13/UPC value to match
	 * @return the product ID of the first matching row, or {@link Optional#empty()} if none found
	 */
	@NonNull
	Optional<ProductId> findFirstProductIdByGtin(@NonNull GTIN gtin);

	Optional<GroupTemplateId> getGroupTemplateIdByProductId(@NonNull ProductId productId);

	Optional<de.metas.product.model.I_M_Product> getProductOfGroupCategory(
			@NonNull GroupCategoryId groupCategoryId,
			@NonNull OrgId targetOrgId);

	@Nullable
	ProductCategoryId retrieveProductCategoryForGroupTemplateId(@NonNull GroupTemplateId groupTemplateId);

	Optional<IssuingToleranceSpec> getIssuingToleranceSpec(@NonNull ProductId productId);

	Set<ProductId> getProductIdsMatchingQueryString(
			@NonNull String queryString,
			@NonNull ClientId clientId,
			@NonNull QueryLimit limit);

	void save(I_M_Product record);

	ImmutableSet<ProductId> retrieveStockedProductIds(@NonNull final ClientId clientId);

	boolean isExistingValue(@NonNull String value, @NonNull ClientId clientId);

	@Value
	class ProductQuery
	{
		/**
		 * Applied if not empty. {@code AND}ed with {@code externalId} if given. At least one of {@code value} or {@code externalId} needs to be given.
		 */
		String value;

		/**
		 * Applied if not {@code null}. {@code AND}ed with {@code value} if given. At least one of {@code value} or {@code externalId} needs to be given.
		 */
		ExternalId externalId;

		OrgId orgId;

		boolean includeAnyOrg;
		boolean outOfTrx;

		@Builder
		private ProductQuery(
				@Nullable final String value,
				@Nullable final ExternalId externalId,
				@NonNull final OrgId orgId,
				@Nullable final Boolean includeAnyOrg,
				@Nullable final Boolean outOfTrx)
		{
			final boolean valueIsSet = !isEmpty(value, true);
			final boolean externalIdIsSet = externalId != null;
			assume(valueIsSet || externalIdIsSet, "At least one of value or externalId need to be specified");

			this.value = value;
			this.externalId = externalId;
			this.orgId = orgId;
			this.includeAnyOrg = coalesceNotNull(includeAnyOrg, false);
			this.outOfTrx = coalesceNotNull(outOfTrx, false);
		}
	}

	Stream<I_M_Product> streamAllProducts(@Nullable Instant since);

	/**
	 * @return product category or null if the productId is null
	 */
	@Nullable
	@Contract("!null -> !null")
	ProductCategoryId retrieveProductCategoryByProductId(@Nullable ProductId productId);

	@Nullable
	ProductAndCategoryId retrieveProductAndCategoryIdByProductId(ProductId productId);

	ImmutableSet<ProductAndCategoryId> retrieveProductAndCategoryIdsByProductIds(@NonNull Set<ProductId> productIds);

	ProductAndCategoryAndManufacturerId retrieveProductAndCategoryAndManufacturerByProductId(ProductId productId);

	Set<ProductAndCategoryAndManufacturerId> retrieveProductAndCategoryAndManufacturersByProductIds(Set<ProductId> productIds);

	String retrieveProductValueByProductId(ProductId productId);

	I_M_Product_Category getProductCategoryById(ProductCategoryId id);

	<T extends I_M_Product_Category> T getProductCategoryById(ProductCategoryId id, Class<T> modelClass);

	/** Like {@link #getProductCategoryById(ProductCategoryId)}, for many ids and in the current transaction. Inactive categories are returned too. */
	ImmutableList<I_M_Product_Category> getProductCategoriesByIdsInTrxIncludingInactive(@NonNull Set<ProductCategoryId> productCategoryIds);

	/**
	 * @return the given product category id plus all of its ancestor category ids (cycle-safe: an ancestor loop is broken off,
	 * yielding just the ids seen up to that point, instead of looping forever).
	 */
	@NonNull
	ImmutableSet<ProductCategoryId> getProductCategoryIdAndAncestors(@NonNull ProductCategoryId productCategoryId);

	/**
	 * Batch variant of {@link #getProductCategoryIdAndAncestors(ProductCategoryId)}: resolves the products' categories in one query.
	 *
	 * @return product id -> that product's category id plus all ancestor category ids; a product with no resolvable
	 * category (e.g. deleted) is simply absent, and callers shall fall back to an empty set
	 */
	@NonNull
	ImmutableMap<ProductId, ImmutableSet<ProductCategoryId>> getProductCategoryIdAndAncestorsByProductIds(@NonNull Set<ProductId> productIds);

	Stream<I_M_Product_Category> streamAllProductCategories();

	String getProductCategoryNameById(ProductCategoryId id);

	Optional<ProductId> getProductIdByResourceId(ResourceId resourceId);

	void updateProductsByResourceIds(Set<ResourceId> resourceIds, Consumer<I_M_Product> productUpdater);

	void updateProductsByResourceIds(Set<ResourceId> resourceIds, BiConsumer<ResourceId, I_M_Product> productUpdater);

	void deleteProductByResourceId(ResourceId resourceId);

	I_M_Product createProduct(CreateProductRequest request);

	void updateProduct(UpdateProductRequest request);

	int getProductGuaranteeDaysMinFallbackProductCategory(@NonNull final ProductId productId);

	int getGuaranteeMonthsInDays(ProductId productId);

	ImmutableList<String> retrieveSupplierApprovalNorms(ProductId productId);

	/**
	 * @return {@code true} if product is used in orders, invoices, shipments or cost-details.
	 */
	boolean isProductUsed(ProductId productId);

	@NonNull
	ImmutableList<I_M_Product> getByIdsInTrx(@NonNull Set<ProductId> productIds);

	/**
	 * Like {@link #getByIdsInTrx(Set)}, but does <b>not</b> filter out inactive records — mirroring
	 * {@link #getByIdInTrx(ProductId)}, which also loads a product regardless of its {@code IsActive} flag.
	 * <p>
	 * Use this where a batch check has to behave exactly like N single-product checks; a product can be
	 * deactivated while documents still reference it, and dropping it from the batch would silently skip it.
	 * Ids with no product at all are simply absent from the result.
	 */
	@NonNull
	ImmutableList<I_M_Product> getByIdsInTrxIncludingInactive(@NonNull Set<ProductId> productIds);
}
