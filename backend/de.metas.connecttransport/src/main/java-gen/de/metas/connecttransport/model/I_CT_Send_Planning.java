package de.metas.connecttransport.model;

import javax.annotation.Nullable;
import org.adempiere.model.ModelColumn;

/** Generated Interface for CT_Send_Planning
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public interface I_CT_Send_Planning 
{

	String Table_Name = "CT_Send_Planning";

//	/** AD_Table_ID=542665 */
//	int Table_ID = org.compiere.model.MTable.getTable_ID(Table_Name);


	/**
	 * Get Client.
	 * Client/Tenant for this installation.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getAD_Client_ID();

	String COLUMNNAME_AD_Client_ID = "AD_Client_ID";

	/**
	 * Set Organisation.
	 * Organisational entity within client
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setAD_Org_ID (int AD_Org_ID);

	/**
	 * Get Organisation.
	 * Organisational entity within client
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getAD_Org_ID();

	String COLUMNNAME_AD_Org_ID = "AD_Org_ID";

	/**
	 * Get Created.
	 * Date this record was created
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getCreated();

	ModelColumn<I_CT_Send_Planning, Object> COLUMN_Created = new ModelColumn<>(I_CT_Send_Planning.class, "Created", null);
	String COLUMNNAME_Created = "Created";

	/**
	 * Get Created By.
	 * User who created this records
	 *
	 * <br>Type: Table
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCreatedBy();

	String COLUMNNAME_CreatedBy = "CreatedBy";

	/**
	 * Set CT send.
	 * Send run to Connect-Transport for a tour instance.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_Send_ID (int CT_Send_ID);

	/**
	 * Get CT send.
	 * Send run to Connect-Transport for a tour instance.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCT_Send_ID();

	ModelColumn<I_CT_Send_Planning, de.metas.connecttransport.model.I_CT_Send> COLUMN_CT_Send_ID = new ModelColumn<>(I_CT_Send_Planning.class, "CT_Send_ID", de.metas.connecttransport.model.I_CT_Send.class);
	String COLUMNNAME_CT_Send_ID = "CT_Send_ID";

	/**
	 * Set CT send planning.
	 * A delivery planning the file of a Connect-Transport send was built from.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_Send_Planning_ID (int CT_Send_Planning_ID);

	/**
	 * Get CT send planning.
	 * A delivery planning the file of a Connect-Transport send was built from.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCT_Send_Planning_ID();

	ModelColumn<I_CT_Send_Planning, Object> COLUMN_CT_Send_Planning_ID = new ModelColumn<>(I_CT_Send_Planning.class, "CT_Send_Planning_ID", null);
	String COLUMNNAME_CT_Send_Planning_ID = "CT_Send_Planning_ID";

	/**
	 * Set CT stop key.
	 * Key of the stop in the Connect-Transport interface.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_StopKey (@Nullable java.lang.String CT_StopKey);

	/**
	 * Get CT stop key.
	 * Key of the stop in the Connect-Transport interface.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getCT_StopKey();

	ModelColumn<I_CT_Send_Planning, Object> COLUMN_CT_StopKey = new ModelColumn<>(I_CT_Send_Planning.class, "CT_StopKey", null);
	String COLUMNNAME_CT_StopKey = "CT_StopKey";

	/**
	 * Set Active.
	 * The record is active in the system
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsActive (boolean IsActive);

	/**
	 * Get Active.
	 * The record is active in the system
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isActive();

	ModelColumn<I_CT_Send_Planning, Object> COLUMN_IsActive = new ModelColumn<>(I_CT_Send_Planning.class, "IsActive", null);
	String COLUMNNAME_IsActive = "IsActive";

	/**
	 * Set Delivery Planning.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setM_Delivery_Planning_ID (int M_Delivery_Planning_ID);

	/**
	 * Get Delivery Planning.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getM_Delivery_Planning_ID();

	ModelColumn<I_CT_Send_Planning, org.compiere.model.I_M_Delivery_Planning> COLUMN_M_Delivery_Planning_ID = new ModelColumn<>(I_CT_Send_Planning.class, "M_Delivery_Planning_ID", org.compiere.model.I_M_Delivery_Planning.class);
	String COLUMNNAME_M_Delivery_Planning_ID = "M_Delivery_Planning_ID";

	/**
	 * Set Return pickup.
	 * Goods fetched from the customer with the next delivery to the address (one row per product).
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setM_ReturnPickup_ID (int M_ReturnPickup_ID);

	/**
	 * Get Return pickup.
	 * Goods fetched from the customer with the next delivery to the address (one row per product).
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getM_ReturnPickup_ID();

	ModelColumn<I_CT_Send_Planning, de.metas.connecttransport.model.I_M_ReturnPickup> COLUMN_M_ReturnPickup_ID = new ModelColumn<>(I_CT_Send_Planning.class, "M_ReturnPickup_ID", de.metas.connecttransport.model.I_M_ReturnPickup.class);
	String COLUMNNAME_M_ReturnPickup_ID = "M_ReturnPickup_ID";

	/**
	 * Get Updated.
	 * Date this record was updated
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getUpdated();

	ModelColumn<I_CT_Send_Planning, Object> COLUMN_Updated = new ModelColumn<>(I_CT_Send_Planning.class, "Updated", null);
	String COLUMNNAME_Updated = "Updated";

	/**
	 * Get Updated By.
	 * User who updated this records
	 *
	 * <br>Type: Table
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getUpdatedBy();

	String COLUMNNAME_UpdatedBy = "UpdatedBy";
}
