/*
 * #%L
 * de.metas.handlingunits.base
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

package de.metas.handlingunits;

import de.metas.bpartner.BPartnerId;
import de.metas.gs1.GTIN;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_Item;
import de.metas.handlingunits.model.I_M_HU_PI_Item;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.pricing.PriceListVersionId;
import de.metas.product.ProductId;
import de.metas.util.ISingletonService;
import lombok.NonNull;
import org.compiere.model.I_M_Product;

import javax.annotation.Nullable;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;

/**
 * This DAO's methods all use a standard ordering which is relevant if a list of items is returned, or (even more relevant) if only the first one out of many matching records is returned. This
 * standard ordering for I_M_HU_PI_Item_Product's is as follows:
 * <ul>
 * <li><code>AD_Client_ID DESC NULLS LAST</code>, i.e. not-system records are preferred</li>
 * <li><code>C_BPartner_ID DESC NULLS LAST</code>, i.e. records with a partner are preferred</li>
 * <li><code>IsAllowAnyProduct DESC</code>, i.e. records which allow any product are preferred</li>
 * <li><code>M_Product_ID DESC, NULLS LAST</code>, i.e. records with a product are preferred</li>
 * <li><code>ValidFrom DESC NULLS LAST</code>, i.e. move recent records are preferred</li>
 * </ul>
 */
public interface IHUPIItemProductDAO extends ISingletonService
{
	@NonNull HUPIItemProduct getById(@NonNull HUPIItemProductId id);

	@NonNull I_M_HU_PI_Item_Product getRecordById(@NonNull HUPIItemProductId id);

	@NonNull I_M_HU_PI_Item_Product create(@NonNull HUPIItemProductCreateRequest request);

	void save(@NonNull I_M_HU_PI_Item_Product record);

	IHUPIItemProductQuery createHUPIItemProductQuery();

	List<I_M_HU_PI_Item_Product> retrievePIMaterialItemProducts(I_M_HU_PI_Item itemDef);

	I_M_HU_PI_Item_Product retrievePIMaterialItemProduct(I_M_HU_PI_Item itemDef, I_M_Product product, ZonedDateTime date);

	/**
	 * Retrieves a I_M_HU_PI_Item_Product for the given <code>huItem</code>, <code>product</code> and <code>date</code>. If there are multiple records for the given parameters, they are ordered using
	 * this DAO's standard ordering (see class-javadoc) and the first one is returned.
	 * <p>
	 * Note that the {@code C_BPArtner_ID} is taken from the given {@code huItem}'s {@link I_M_HU}.
	 */
	@Nullable
	I_M_HU_PI_Item_Product retrievePIMaterialItemProduct(I_M_HU_Item huItem, ProductId productId, ZonedDateTime date);

	/**
	 * Retrieves a I_M_HU_PI_Item_Product for the given <code>huItem</code>, <code>product</code> and <code>date</code>. If there are multiple records for the given parameters, they are ordered using
	 * this DAO's standard ordering (see class-javadoc) and the first one is returned. Attempt to match partner if available.
	 */
	@Nullable
	I_M_HU_PI_Item_Product retrievePIMaterialItemProduct(@NonNull I_M_HU_PI_Item itemDef, @Nullable BPartnerId partnerId, @NonNull ProductId productId, @Nullable ZonedDateTime date);

	I_M_HU_PI_Item_Product retrieveVirtualPIMaterialItemProduct(Properties ctx);

	/**
	 * Retrieve material item product based on product and partner. Also, specify if infinite capacity is allowed or not. Generally, infinite capacities are OK only in orders, but not in material
	 * receipts etc.
	 *
	 * @param date                  date on which the item shall be valid
	 * @param huUnitType            (TU or LU)
	 * @param allowInfiniteCapacity if false, then the retrieved product is guaranteed to have <code>IsInfiniteCapacity</code> being <code>false</code>.
	 */
	@Nullable I_M_HU_PI_Item_Product retrieveMaterialItemProduct(ProductId productId, BPartnerId bpartner, ZonedDateTime date, String huUnitType, boolean allowInfiniteCapacity);

	/**
	 * Similar to {@link #retrieveMaterialItemProduct(ProductId, BPartnerId, ZonedDateTime, String, boolean)}, but with the additional condition that the PIIP also has the given <code>packagingProduct</code>.<br>
	 * Currently, this is useful if a counter order line and a counter packaging line was created, and now the counter order line's PIIP needs to be updated to the one that matches both the order line and packaging line.
	 *
	 * @param packagingProductId    optional, may be <code>null</code>. <br>
	 *                              If <code>null</code> then this method behaves like {@link #retrieveMaterialItemProduct(ProductId, BPartnerId, ZonedDateTime, String, boolean)}.
	 * @implSpec <a href="https://metasfresh.atlassian.net/browse/FRESH-386">task</a>
	 */
	@Nullable I_M_HU_PI_Item_Product retrieveMaterialItemProduct(ProductId productId, BPartnerId bpartnerId, ZonedDateTime date, String huUnitType, boolean allowInfiniteCapacity, @Nullable ProductId packagingProductId);

	@NonNull List<I_M_HU_PI_Item_Product> retrieveHUItemProducts(Properties ctx, IHUPIItemProductQuery queryVO, String trxName);

	/**
	 * @return true if any of <code>itemProducts</code> list is matching <code>queryVO</code>
	 */
	boolean matches(Properties ctx, Collection<I_M_HU_PI_Item_Product> itemProducts, IHUPIItemProductQuery queryVO);

	/**
	 * Check if given <code>queryVO</code> returns any result from database
	 *
	 * @return true if at least one {@link I_M_HU_PI_Item_Product} was found and matches our query
	 */
	boolean matches(Properties ctx, IHUPIItemProductQuery queryVO, String trxName);

	/**
	 * Retrieve all the M_HU_PI_Item_Product entries (active and inactive) for a certain product.
	 */
	List<I_M_HU_PI_Item_Product> retrieveAllForProduct(I_M_Product product);

	List<I_M_HU_PI_Item_Product> retrieveAllForProducts(@NonNull Set<ProductId> productIdSet);

	List<I_M_HU_PI_Item_Product> retrieveForProducts(@NonNull Set<ProductId> productIdSet, @Nullable BPartnerId partnerId);

	List<I_M_HU_PI_Item_Product> retrieveForBPartner(@NonNull BPartnerId partnerId);

	/**
	 * Invoke {@link #retrieveTUs(Properties, ProductId, BPartnerId, boolean)} with {@code allowInfiniteCapacity = false}.
	 */
	List<I_M_HU_PI_Item_Product> retrieveTUs(Properties ctx, ProductId cuProductId, BPartnerId bpartnerId);

	/**
	 * Retrieve available {@link I_M_HU_PI_Item_Product}s for TUs which are matching our product and bpartner.
	 * <p>
	 * NOTE: the default bpartner's TU, if any, will be returned first.
	 */
	List<I_M_HU_PI_Item_Product> retrieveTUs(Properties ctx, @NonNull ProductId cuProductId, @Nullable BPartnerId bpartnerId, boolean allowInfiniteCapacity);

	Optional<I_M_HU_PI_Item_Product> retrieveDefaultForProduct(ProductId productId, BPartnerId bpartnerId, ZonedDateTime date);

	/**
	 * Like {@link #retrieveDefaultForProduct(ProductId, BPartnerId, ZonedDateTime)}, but when
	 * {@code priceListVersionId} is not {@code null}, only a packing instruction that an
	 * {@code M_ProductPrice} of that price list version references is returned.
	 * <p>
	 * Use this from a pricing-aware caller: a packing instruction that no product price references cannot
	 * be priced, so defaulting it onto a document line makes that line uncompletable.
	 * <p>
	 * Unlike the older overloads, {@code date} is nullable here and means "no validity filter" — a
	 * pre-save callout or interceptor can legitimately run before any date column is populated, and must
	 * not be made to blow up over it.
	 */
	Optional<I_M_HU_PI_Item_Product> retrieveDefaultForProduct(
			ProductId productId,
			@Nullable BPartnerId bpartnerId,
			@Nullable ZonedDateTime date,
			@Nullable PriceListVersionId priceListVersionId);

	Optional<HUPIItemProductId> retrieveDefaultIdForProduct(ProductId productId, BPartnerId bpartnerId, ZonedDateTime date);

	/**
	 * @see #retrieveDefaultForProduct(ProductId, BPartnerId, ZonedDateTime, PriceListVersionId)
	 */
	Optional<HUPIItemProductId> retrieveDefaultIdForProduct(
			ProductId productId,
			@Nullable BPartnerId bpartnerId,
			@Nullable ZonedDateTime date,
			@Nullable PriceListVersionId priceListVersionId);

	@Nullable
	I_M_HU_PI_Item_Product retrieveDefaultForProduct(@NonNull ProductId productId, @NonNull ZonedDateTime date);

	/**
	 * Finds the first {@link I_M_HU_PI_Item_Product} row matching the given GTIN/EAN_TU/UPC value,
	 * filtered by the given validity date.
	 * Rows are ordered by {@code ValidFrom DESC} (most recent first) then by ID ascending as a tiebreak.
	 * Only active records with a {@code M_Product_ID} pointing to an <em>active</em> product
	 * are considered — stale PIIP rows left behind by a product-consolidation run are excluded.
	 *
	 * @param gtin the GTIN/EAN_TU/UPC value to match
	 * @param date the reference date for the validity filter; {@code null} means no validity filter is applied
	 * @return the first matching row as a {@link ProductAndHUPIItemProductId} carrying product and PIIP IDs,
	 *         or {@link Optional#empty()} if none found
	 */
	@NonNull
	Optional<ProductAndHUPIItemProductId> findFirstByGtin(@NonNull GTIN gtin, @Nullable ZonedDateTime date);

	/**
	 * Like {@link #findFirstByGtin(GTIN, ZonedDateTime)}, but additionally scoped to the given partner:
	 * only rows whose {@code C_BPartner_ID} equals {@code bpartnerId} (or is unset) are considered, and a
	 * partner-specific row is preferred over a generic one. This mirrors the partner dimension of val rule
	 * {@code M_HU_PI_Item_Product_For_Org_and_Product_and_DatePromised} and of the EDI barcode-lookup view,
	 * so a barcode shared across partners cannot resolve to another partner's packing instruction.
	 * A {@code null} {@code bpartnerId} applies no partner scoping (identical to the two-arg variant).
	 */
	@NonNull
	Optional<ProductAndHUPIItemProductId> findFirstByGtin(@NonNull GTIN gtin, @Nullable BPartnerId bpartnerId, @Nullable ZonedDateTime date);

	/**
	 * Same matching as {@link #findFirstByGtin(GTIN, BPartnerId, ZonedDateTime)} (GTIN, partner scope, active rows of active products)
	 * but without the validity-date filter. Ordered by {@code ValidFrom} ascending, then by ID.
	 */
	@NonNull
	List<I_M_HU_PI_Item_Product> retrieveByGtinIgnoringDate(@NonNull GTIN gtin, @Nullable BPartnerId bpartnerId);
}
