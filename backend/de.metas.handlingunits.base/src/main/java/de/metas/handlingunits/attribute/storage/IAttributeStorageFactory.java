package de.metas.handlingunits.attribute.storage;

/*
 * #%L
 * de.metas.handlingunits.base
 * %%
 * Copyright (C) 2015 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program.  If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

import com.google.common.collect.ImmutableMap;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.attribute.IHUAttributesDAO;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.storage.IHUStorageDAO;
import de.metas.handlingunits.storage.IHUStorageFactory;
import org.adempiere.mm.attributes.api.ImmutableAttributeSet;

import lombok.NonNull;

import javax.annotation.Nullable;
import java.util.Collection;

/**
 * Attribute Storage Factory. Hint: use {@link IAttributeStorageFactoryService} to get an instance.
 */
public interface IAttributeStorageFactory
{
	/**
	 * Add {@link IAttributeStorageListener} to be added to all {@link IAttributeStorage}s that are created by this instance.
	 */
	void addAttributeStorageListener(IAttributeStorageListener listener);

	/**
	 * Removes {@link IAttributeStorageListener} if it was registered.
	 * <p>
	 * If it was not, this method silently ignores it.
	 */
	void removeAttributeStorageListener(IAttributeStorageListener listener);

	/**
	 * @return true if given model can be handled by this factory
	 */
	boolean isHandled(Object model);

	/**
	 * @return attribute storage; never return null
	 */
	IAttributeStorage getAttributeStorage(Object model);

	/**
	 * @return the attribute storage of each given HU, by HU ID. For now one by one: the single place to load them in one go.
	 */
	default ImmutableMap<HuId, IAttributeStorage> getAttributeStorages(@NonNull final Collection<I_M_HU> hus)
	{
		final ImmutableMap.Builder<HuId, IAttributeStorage> result = ImmutableMap.builder();
		for (final I_M_HU hu : hus)
		{
			result.put(HuId.ofRepoId(hu.getM_HU_ID()), getAttributeStorage(hu));
		}
		return result.build();
	}

	default ImmutableAttributeSet getImmutableAttributeSet(final I_M_HU hu)
	{
		return ImmutableAttributeSet.copyOf(getAttributeStorage(hu));
	}

	/**
	 * Gets {@link IAttributeStorage} if <code>model</code> is handled or <code>null</code> otherwise.
	 * <p>
	 * NOTE: this method was introduced for the sake of optimizations, because some factories cannot tell if the model is handled until they fetch them.
	 *
	 * @return attribute storage or null
	 */
	@Nullable
	IAttributeStorage getAttributeStorageIfHandled(Object model);

	IHUAttributesDAO getHUAttributesDAO();

	void setHUAttributesDAO(IHUAttributesDAO huAttributesDAO);

	IHUStorageDAO getHUStorageDAO();

	IHUStorageFactory getHUStorageFactory();

	void setHUStorageFactory(IHUStorageFactory huStorageFactory);

	void flush();
}
