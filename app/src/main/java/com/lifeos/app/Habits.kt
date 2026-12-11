package com.lifeos.app
import androidx.room.*
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.util.UUID

@Entity(tableName="habits")
data class Habit(@PrimaryKey val id:String,val title:String,val createdDate:String,val active:Boolean=true)
@Entity(tableName="habit_days",primaryKeys=["habitId","day"])
data class HabitDay(val habitId:String,val day:String)
@Dao interface HabitDao{
    @Query("SELECT * FROM habits ORDER BY createdDate,id") fun habits():Flow<List<Habit>>
    @Query("SELECT * FROM habit_days ORDER BY day DESC") fun days():Flow<List<HabitDay>>
    @Query("SELECT * FROM habits WHERE id=:id") suspend fun habit(id:String):Habit?
    @Insert suspend fun insert(row:Habit)
    @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun checkin(row:HabitDay):Long
    @Query("DELETE FROM habit_days WHERE habitId=:id AND day=:day") suspend fun undo(id:String,day:String)
    @Query("UPDATE habits SET active=0 WHERE id=:id") suspend fun archive(id:String):Int
}
class HabitRepository(private val db:LifeDatabase){
    private val dao=db.habitDao()
    val habits=dao.habits();val days=dao.days()
    suspend fun add(title:String){require(title.isNotBlank()&&title.length<=100);dao.insert(Habit(UUID.randomUUID().toString(),title.trim(),LocalDate.now().toString()))}
    suspend fun check(id:String,day:LocalDate,done:Boolean){
        db.withTransaction{val h=dao.habit(id)?:error("Habit missing");require(h.active&&day<=LocalDate.now()&&day>=LocalDate.parse(h.createdDate))
            if(done)dao.checkin(HabitDay(id,day.toString()))else dao.undo(id,day.toString())
        }
    }
    suspend fun archive(id:String){check(dao.archive(id)==1)}
}
