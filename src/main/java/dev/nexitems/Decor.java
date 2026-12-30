package dev.nexitems;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;

final class Decor implements Listener {
    private final NexItems app;
    private final NamespacedKey mark;
    Decor(NexItems app){this.app=app;mark=new NamespacedKey(app,"decor");}

    private String tag(ItemDisplay display){
        return display.getPersistentDataContainer().get(mark,PersistentDataType.STRING);
    }
    private ItemDisplay at(Block b){
        var center=b.getLocation().add(.5,.5,.5);
        for(Entity e:b.getWorld().getNearbyEntities(center,.45,.45,.45)){
            if(e instanceof ItemDisplay display && tag(display)!=null && display.getLocation().getBlock().equals(b))return display;
        }
        return null;
    }
    private void place(Block b,NexItems.Relic r){
        if(b.getType()!=r.base()||at(b)!=null)return;
        var item=app.stack(r,null);
        var meta=item.getItemMeta();
        meta.setItemModel(new NamespacedKey(app,r.id()));
        item.setItemMeta(meta);
        b.getWorld().spawn(b.getLocation().add(.5,.5,.5),ItemDisplay.class,d->{
            d.getPersistentDataContainer().set(mark,PersistentDataType.STRING,r.id());
            d.setPersistent(true);
            d.setItemDisplayTransform(r.kind().equals("furniture")?ItemDisplay.ItemDisplayTransform.NONE:ItemDisplay.ItemDisplayTransform.FIXED);
            d.setItemStack(item);
            d.setDisplayWidth(1.1f);
            d.setDisplayHeight(1.1f);
            d.setVisibleByDefault(false);
        });
        for(Player p:b.getWorld().getPlayers())if(app.loaded.contains(p.getUniqueId())||app.settings.getBoolean("manual-pack")){
            if(p.getLocation().distanceSquared(b.getLocation())<6400){var entity=at(b);if(entity!=null)p.showEntity(app,entity);}
        }
    }
    void show(Player p){
        boolean visible=app.loaded.contains(p.getUniqueId())||app.settings.getBoolean("manual-pack");
        for(Entity e:p.getNearbyEntities(80,80,80))if(e instanceof ItemDisplay d&&tag(d)!=null){
            if(visible && !p.canSee(d))p.showEntity(app,d);
            if(!visible && p.canSee(d))p.hideEntity(app,d);
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void protect(BlockPlaceEvent e){
        if(at(e.getBlockPlaced())!=null){e.setCancelled(true);return;}
        var r=app.items.get(app.id(e.getItemInHand()));
        if(r==null)return;
        String permission=app.settings.getString("items."+r.id()+".permission","");
        if(!Set.of("block","furniture","ore").contains(r.kind())||!e.getPlayer().hasPermission("nexitems.use")
            ||!permission.isEmpty()&&!e.getPlayer().hasPermission(permission))e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void placed(BlockPlaceEvent e){
        var r=app.items.get(app.id(e.getItemInHand()));
        if(r==null)return;
        Block block=e.getBlockPlaced();
        Bukkit.getScheduler().runTask(app,()->{
            if(!e.isCancelled()&&block.getWorld().isChunkLoaded(block.getX()>>4,block.getZ()>>4))place(block,r);
        });
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void broken(BlockBreakEvent e){
        ItemDisplay display=at(e.getBlock());
        if(display==null)return;
        Bukkit.getScheduler().runTask(app,()->{
            if(!e.isCancelled()&&display.isValid())display.remove();
        });
    }
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
    public void drops(BlockDropItemEvent e){
        ItemDisplay display=at(e.getBlock());
        if(display==null||e.getItems().isEmpty()||e.getPlayer().getGameMode()==GameMode.CREATIVE)return;
        var r=app.items.get(tag(display));
        if(r==null||e.getBlockState().getType()!=r.base())return;
        if(r.kind().equals("ore")&&!e.getPlayer().getInventory().getItemInMainHand().containsEnchantment(org.bukkit.enchantments.Enchantment.SILK_TOUCH))
            r=app.items.getOrDefault("tide",r);
        e.getItems().get(0).setItemStack(app.stack(r,e.getPlayer()));
        e.getItems().subList(1,e.getItems().size()).clear();
    }
    @EventHandler(ignoreCancelled=true) public void push(BlockPistonExtendEvent e){
        if(e.getBlocks().stream().anyMatch(b->at(b)!=null))e.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true) public void pull(BlockPistonRetractEvent e){
        if(e.getBlocks().stream().anyMatch(b->at(b)!=null))e.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true) public void burn(BlockBurnEvent e){if(at(e.getBlock())!=null)e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true) public void blast(EntityExplodeEvent e){e.blockList().removeIf(b->at(b)!=null);}
    @EventHandler(ignoreCancelled=true) public void blast(BlockExplodeEvent e){e.blockList().removeIf(b->at(b)!=null);}
    @EventHandler public void generate(ChunkLoadEvent e){
        if(!e.isNewChunk()||!app.settings.getBoolean("ore.enabled")||e.getWorld().getEnvironment()!=World.Environment.NORMAL)return;
        World world=e.getWorld();
        int x=e.getChunk().getX(),z=e.getChunk().getZ();
        Random random=new Random(world.getSeed() ^ x*341873128712L ^ z*132897987541L);
        if(random.nextDouble()*100>=app.settings.getDouble("ore.chance-percent",12))return;
        Bukkit.getScheduler().runTask(app,()->{
            var ore=app.items.get("azure_ore");
            if(ore==null||!ore.kind().equals("ore")||!world.isChunkLoaded(x,z)||!app.settings.getBoolean("ore.enabled"))return;
            int lo=Math.max(world.getMinHeight(),app.settings.getInt("ore.min-y",-32));
            int hi=Math.min(world.getMaxHeight()-1,app.settings.getInt("ore.max-y",48));
            if(hi<lo)return;
            for(int i=0;i<8;i++){
                Block b=world.getBlockAt(x*16+random.nextInt(16),lo+random.nextInt(hi-lo+1),z*16+random.nextInt(16));
                if(b.getType()!=Material.STONE&&b.getType()!=Material.DEEPSLATE)continue;
                b.setType(ore.base(),false);
                place(b,ore);
                break;
            }
        });
    }
}
