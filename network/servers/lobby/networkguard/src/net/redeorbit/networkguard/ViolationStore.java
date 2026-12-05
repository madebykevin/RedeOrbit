package net.redeorbit.networkguard;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.util.*;

final class ViolationStore {
    record Entry(long timestamp, UUID id, String player, String world, String check, double before, double after, String evidence) {}
    private final File file;
    private final int maxEntries, maxVl, decayAfter, decayEvery, decayPoints, retentionDays;
    private YamlConfiguration data;
    private final Deque<Entry> history = new ArrayDeque<>();
    private final Map<UUID, Long> lastAlert = new HashMap<>();
    ViolationStore(File file, int maxEntries, int maxVl, int decayAfter, int decayEvery, int decayPoints, int retentionDays) {
        this.file=file; this.maxEntries=Math.max(1,maxEntries); this.maxVl=Math.max(1,maxVl);
        this.decayAfter=Math.max(1,decayAfter); this.decayEvery=Math.max(1,decayEvery); this.decayPoints=Math.max(1,decayPoints);
        this.retentionDays=Math.max(1,retentionDays);
        data=YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section=data.getConfigurationSection("history");
        if(section!=null) for(String key: section.getKeys(false)) {
            ConfigurationSection e=section.getConfigurationSection(key); if(e==null) continue;
            UUID id; try { id=UUID.fromString(e.getString("uuid","00000000-0000-0000-0000-000000000000")); } catch (IllegalArgumentException ex) { id=new UUID(0,0); }
            history.addLast(new Entry(e.getLong("time"),id,e.getString("player","?"),e.getString("world","?"),e.getString("check","?"),e.getDouble("before"),e.getDouble("after"),e.getString("evidence","")));
        }
        long cutoff=System.currentTimeMillis()-this.retentionDays*86_400_000L;
        history.removeIf(e->e.timestamp()<cutoff);
        ConfigurationSection players=data.getConfigurationSection("players");
        if(players!=null)for(String id:players.getKeys(false)){ConfigurationSection p=players.getConfigurationSection(id);if(p==null)continue;boolean fresh=false;for(String check:p.getKeys(false))if(p.getLong(check+".last",0)>=cutoff){fresh=true;break;}if(!fresh)data.set("players."+id,null);}
        trim();
    }
    synchronized Entry record(UUID id,String player,String world,String check,String evidence,long now) {
        String base="players."+id+"."+check.toLowerCase(Locale.ROOT);
        long last=data.getLong(base+".last",now); double before=decayed(data.getDouble(base+".vl"),last,now);
        double after=Math.min(maxVl,before+1.0);
        data.set(base+".vl",after); data.set(base+".last",now);
        Entry entry=new Entry(now,id,player,world,check,before,after,evidence);
        history.addLast(entry); trim(); return entry;
    }
    synchronized Map<String,Double> levels(UUID id,long now) {
        Map<String,Double> out=new TreeMap<>(); ConfigurationSection s=data.getConfigurationSection("players."+id);
        if(s==null)return out;
        for(String check:s.getKeys(false)) { long last=s.getLong(check+".last",now); out.put(check,decayed(s.getDouble(check+".vl"),last,now)); }
        return out;
    }
    synchronized List<Entry> history(UUID id,int limit) { List<Entry> out=new ArrayList<>(); Iterator<Entry> it=history.descendingIterator(); while(it.hasNext()&&out.size()<limit){Entry e=it.next(); if(e.id().equals(id))out.add(e);} return out; }
    synchronized List<Entry> historyByName(String name,int limit) { List<Entry> out=new ArrayList<>(); Iterator<Entry> it=history.descendingIterator(); while(it.hasNext()&&out.size()<limit){Entry e=it.next();if(e.player().equalsIgnoreCase(name))out.add(e);}return out; }
    synchronized boolean alertReady(UUID id,long now,long cooldownMs) { long previous=lastAlert.getOrDefault(id,0L); if(now-previous<cooldownMs)return false;lastAlert.put(id,now);return true; }
    synchronized void save() throws IOException {
        data.set("history",null); int i=0; for(Entry e:history){String p="history."+(i++);data.set(p+".time",e.timestamp());data.set(p+".uuid",e.id().toString());data.set(p+".player",e.player());data.set(p+".world",e.world());data.set(p+".check",e.check());data.set(p+".before",e.before());data.set(p+".after",e.after());data.set(p+".evidence",e.evidence());}
        data.save(file);
    }
    synchronized Deque<Entry> snapshotHistory(){return new ArrayDeque<>(history);}
    static String time(long ms){return Instant.ofEpochMilli(ms).toString();}
    private double decayed(double value,long last,long now){ long age=Math.max(0,now-last);if(age<=decayAfter*1000L)return value;long intervals=(age-decayAfter*1000L)/(decayEvery*1000L);return Math.max(0,value-intervals*decayPoints); }
    private void trim(){while(history.size()>maxEntries)history.removeFirst();}
}
