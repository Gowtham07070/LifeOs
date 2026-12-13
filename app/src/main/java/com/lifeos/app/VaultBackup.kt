package com.lifeos.app

import android.database.Cursor
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.lifeos.core.BackupCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

class VaultBackup(private val db:LifeDatabase){
    companion object{
        private const val SCHEMA=9
        private const val MAX_ROWS=250_000
        private val tables=listOf("accounts","expenses","transfers","savings_goals","savings_movements","budgets","bills","bill_payments","payment_inbox","task_projects","tasks","subtasks","focus_sessions","workspaces","workspace_members","company_expenses","company_shares","company_repayments","assignment_drafts","outbox","habits","habit_days")
    }
    private data class Col(val name:String,val type:String,val required:Boolean)
    private fun columns(sql:SupportSQLiteDatabase,table:String):List<Col>{
        require(table in tables)
        return sql.query("PRAGMA table_info(\""+table+"\")").use{c->
            buildList{
                while(c.moveToNext())add(Col(c.getString(1),c.getString(2),c.getInt(3)!=0||c.getInt(5)!=0))
            }.also{require(it.isNotEmpty()&&it.all{col->col.type=="TEXT"||col.type=="INTEGER"})}
        }
    }
    private fun quote(name:String)="\""+name.replace("\"","\"\"")+"\""
    private fun snapshot(sql:SupportSQLiteDatabase):ByteArray{
            require(sql.version==SCHEMA)
            val data=JSONObject()
            var total=0
            for(table in tables){
                val cols=columns(sql,table).sortedBy{it.name}
                val rows=JSONArray()
                sql.query("SELECT "+cols.joinToString(","){quote(it.name)}+" FROM "+quote(table)+" ORDER BY "+cols.joinToString(","){quote(it.name)}).use{c->
                    while(c.moveToNext()){
                        require(++total<=MAX_ROWS)
                        val row=JSONArray()
                        for(i in cols.indices)row.put(when(c.getType(i)){
                            Cursor.FIELD_TYPE_NULL->JSONObject.NULL
                            Cursor.FIELD_TYPE_INTEGER->c.getLong(i)
                            Cursor.FIELD_TYPE_STRING->c.getString(i)
                            else->error("Unexpected data type")
                        })
                        rows.put(row)
                    }
                }
                data.put(table,JSONObject().put("columns",JSONArray(cols.map{it.name})).put("rows",rows))
            }
            return JSONObject().put("schema",SCHEMA).put("tables",data).toString().toByteArray(Charsets.UTF_8)
    }
    internal fun digest(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
    internal suspend fun snapshotBytes():ByteArray=withContext(Dispatchers.IO){db.withTransaction{snapshot(db.openHelper.writableDatabase)}}
    suspend fun export(password:CharArray):ByteArray=withContext(Dispatchers.IO){
        val plain=snapshotBytes()
        try{BackupCipher.encrypt(plain,password)}finally{plain.fill(0)}
    }
    suspend fun restore(envelope:ByteArray,password:CharArray){importSnapshot(envelope,password,null){true}}
    internal suspend fun importSnapshot(envelope:ByteArray,password:CharArray,expected:String?,authorized:()->Boolean):String=withContext(Dispatchers.IO){
        val plain=BackupCipher.decrypt(envelope,password)
        try{
            val root=JSONObject(String(plain,Charsets.UTF_8))
            val version=root.getInt("schema")
            require(version in 8..SCHEMA){"Unsupported backup schema"}
            // An older snapshot lacks newer tables (schema 8 has no habits). Restoring it into an empty vault is safe,
            // but applying it during sync would delete local rows that the snapshot cannot carry, so sync refuses it.
            require(expected==null||version==SCHEMA){"Cloud snapshot comes from an older LifeOS version; update every device before syncing"}
            val importTables=if(version==8)tables.filterNot{it in setOf("habits","habit_days")} else tables
            val data=root.getJSONObject("tables")
            require(data.keys().asSequence().toSet()==importTables.toSet())
            db.withTransaction{
                val sql=db.openHelper.writableDatabase
                require(sql.version==SCHEMA)
                check(authorized()){"Account changed"}
                if(expected==null){for(table in tables)sql.query("SELECT COUNT(*) FROM "+quote(table)).use{c->check(c.moveToFirst()&&c.getLong(0)==0L){"Restore requires an empty vault"}}}
                else {
                    val current=snapshot(sql)
                    try{check(digest(current)==expected){"Local records changed during sync"}}finally{current.fill(0)}
                    for(table in tables.asReversed())sql.execSQL("DELETE FROM "+quote(table))
                }
                var total=0
                for(table in importTables){
                    val spec=data.getJSONObject(table)
                    val actual=columns(sql,table)
                    val stored=spec.getJSONArray("columns")
                    val names=(0 until stored.length()).map{stored.getString(it)}
                    require(names.size==actual.size&&names.toSet()==actual.map{it.name}.toSet())
                    val cols=names.map{name->actual.single{it.name==name}}
                    val rows=spec.getJSONArray("rows")
                    val insert="INSERT INTO "+quote(table)+" ("+cols.joinToString(","){quote(it.name)}+") VALUES ("+cols.joinToString(","){"?"}+")"
                    for(i in 0 until rows.length()){
                        require(++total<=MAX_ROWS)
                        val row=rows.getJSONArray(i)
                        require(row.length()==cols.size)
                        val args=Array<Any?>(cols.size){j->
                            val v=row.get(j)
                            when{
                                v==JSONObject.NULL->{require(!cols[j].required);null}
                                cols[j].type=="TEXT"->{require(v is String);v}
                                cols[j].type=="INTEGER"->{require(v is Int||v is Long);(v as Number).toLong()}
                                else->error("Invalid backup value")
                            }
                        }
                        sql.execSQL(insert,args)
                    }
                }
                check(authorized()){"Account changed"}
                val restored=snapshot(sql)
                try{digest(restored)}finally{restored.fill(0)}
            }
        }finally{plain.fill(0)}
    }
}
