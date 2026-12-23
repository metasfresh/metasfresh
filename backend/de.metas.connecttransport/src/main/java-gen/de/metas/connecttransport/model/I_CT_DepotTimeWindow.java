package de.metas.connecttransport.model;

import org.adempiere.model.ModelColumn;

/** Generated Interface for CT_DepotTimeWindow
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public interface I_CT_DepotTimeWindow 
{

	String Table_Name = "CT_DepotTimeWindow";

//	/** AD_Table_ID=542663 */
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

	ModelColumn<I_CT_DepotTimeWindow, Object> COLUMN_Created = new ModelColumn<>(I_CT_DepotTimeWindow.class, "Created", null);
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
	 * Set CT depot time window.
	 * Time window of a depot for a tour in Connect-Transport.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_DepotTimeWindow_ID (int CT_DepotTimeWindow_ID);

	/**
	 * Get CT depot time window.
	 * Time window of a depot for a tour in Connect-Transport.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCT_DepotTimeWindow_ID();

	ModelColumn<I_CT_DepotTimeWindow, Object> COLUMN_CT_DepotTimeWindow_ID = new ModelColumn<>(I_CT_DepotTimeWindow.class, "CT_DepotTimeWindow_ID", null);
	String COLUMNNAME_CT_DepotTimeWindow_ID = "CT_DepotTimeWindow_ID";

	/**
	 * Set CT earliest.
	 * Earliest time of the window.
	 *
	 * <br>Type: Time
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_TimeEarliest (java.sql.Timestamp CT_TimeEarliest);

	/**
	 * Get CT earliest.
	 * Earliest time of the window.
	 *
	 * <br>Type: Time
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getCT_TimeEarliest();

	ModelColumn<I_CT_DepotTimeWindow, Object> COLUMN_CT_TimeEarliest = new ModelColumn<>(I_CT_DepotTimeWindow.class, "CT_TimeEarliest", null);
	String COLUMNNAME_CT_TimeEarliest = "CT_TimeEarliest";

	/**
	 * Set CT latest.
	 * Latest time of the window.
	 *
	 * <br>Type: Time
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_TimeLatest (java.sql.Timestamp CT_TimeLatest);

	/**
	 * Get CT latest.
	 * Latest time of the window.
	 *
	 * <br>Type: Time
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getCT_TimeLatest();

	ModelColumn<I_CT_DepotTimeWindow, Object> COLUMN_CT_TimeLatest = new ModelColumn<>(I_CT_DepotTimeWindow.class, "CT_TimeLatest", null);
	String COLUMNNAME_CT_TimeLatest = "CT_TimeLatest";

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

	ModelColumn<I_CT_DepotTimeWindow, Object> COLUMN_IsActive = new ModelColumn<>(I_CT_DepotTimeWindow.class, "IsActive", null);
	String COLUMNNAME_IsActive = "IsActive";

	/**
	 * Set Tour.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setM_Tour_ID (int M_Tour_ID);

	/**
	 * Get Tour.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getM_Tour_ID();

	ModelColumn<I_CT_DepotTimeWindow, Object> COLUMN_M_Tour_ID = new ModelColumn<>(I_CT_DepotTimeWindow.class, "M_Tour_ID", null);
	String COLUMNNAME_M_Tour_ID = "M_Tour_ID";

	/**
	 * Set Warehouse.
	 * Storage Warehouse and Service Point
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setM_Warehouse_ID (int M_Warehouse_ID);

	/**
	 * Get Warehouse.
	 * Storage Warehouse and Service Point
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getM_Warehouse_ID();

	String COLUMNNAME_M_Warehouse_ID = "M_Warehouse_ID";

	/**
	 * Get Updated.
	 * Date this record was updated
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getUpdated();

	ModelColumn<I_CT_DepotTimeWindow, Object> COLUMN_Updated = new ModelColumn<>(I_CT_DepotTimeWindow.class, "Updated", null);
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
