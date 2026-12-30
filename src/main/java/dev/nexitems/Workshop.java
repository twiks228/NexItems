package dev.nexitems;

import java.io.File;
import java.nio.file.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.configuration.file.YamlConfiguration;

final class Workshop implements Listener {
    private final NexItems app;
    Workshop(NexItems app){this.app=app;}

    static final class Screen implements InventoryHolder {
        final Inventory inv;
        final List<NexItems.Relic> rows;
        final int index;
        final String revision;
        boolean busy;
        List<String> recipe;
        Screen(NexItems app,Player p,int index){
            this.index=index;
            rows=List.copyOf(app.items.values());
            revision=app.settings.saveToString();
            inv=Bukkit.createInventory(this,27,"§3NexItems §8• "+app.tr(p,"Editor","Редактор"));
        }
        public Inventory getInventory(){return inv;}
    }
    void emoji(Player p){
        if(!app.loaded.contains(p.getUniqueId())&&!app.settings.getBoolean("manual-pack")){
            app.say(p,"Load the pack with /ni download","Загрузите пакет через /ni download");return;
        }
        int i=0;
        for(String id:List.of("tide","ember","gale","dusk")){
            String glyph=Character.toString(0xe510+i++);
            var component=new net.md_5.bungee.api.chat.TextComponent(glyph+"  "+id+" • "+app.tr(p,"Copy","Копировать"));
            component.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(net.md_5.bungee.api.chat.ClickEvent.Action.COPY_TO_CLIPBOARD,glyph));
            p.spigot().sendMessage(component);
        }
    }
    void open(Player p,int index){
        if(!p.hasPermission("nexitems.edit"))return;
        var screen=new Screen(app,p,Math.floorMod(index,app.items.size()));
        var inv=screen.inv;
        var r=screen.rows.get(screen.index);
        inv.setItem(4,app.stack(r,p));
        inv.setItem(18,app.button(Material.ARROW,"←"));
        inv.setItem(26,app.button(Material.ARROW,"→"));
        inv.setItem(22,app.button(Material.BARRIER,app.tr(p,"Close","Закрыть")));
        inv.setItem(13,app.button(Material.NAME_TAG,app.tr(p,"Cycle name color","Сменить цвет названия")));
        inv.setItem(20,app.button(Material.CRAFTING_TABLE,app.tr(p,"Preview recipe from hotbar","Рецепт из хотбара • просмотр")));
        if(r.kind().equals("relic")){
            inv.setItem(24,app.button(Material.BREWING_STAND,app.tr(p,"Cycle ability","Сменить способность")));
            inv.setItem(10,app.button(Material.CLOCK,app.tr(p,"Cooldown −5s","Задержка −5с")));
            inv.setItem(11,app.button(Material.CLOCK,app.tr(p,"Cooldown +5s","Задержка +5с")));
            inv.setItem(15,app.button(Material.HONEY_BOTTLE,app.tr(p,"Duration −5s","Время −5с")));
            inv.setItem(16,app.button(Material.HONEY_BOTTLE,app.tr(p,"Duration +5s","Время +5с")));
        }
        p.openInventory(inv);
    }
    @EventHandler public void drag(InventoryDragEvent e){
        if(e.getView().getTopInventory().getHolder() instanceof Screen)e.setCancelled(true);
    }
    @EventHandler public void click(InventoryClickEvent e){
        if(!(e.getView().getTopInventory().getHolder() instanceof Screen screen))return;
        e.setCancelled(true);
        int slot=e.getRawSlot();
        if(!(e.getWhoClicked() instanceof Player p)||screen.busy||e.getClick()!=ClickType.LEFT||
           slot<0||slot>=27||slot==4||screen.inv.getItem(slot)==null)return;
        screen.busy=true;
        Bukkit.getScheduler().runTask(app,()->{
            screen.busy=false;
            if(!p.isOnline()||!p.hasPermission("nexitems.edit")||p.getOpenInventory().getTopInventory().getHolder()!=screen)return;
            if(slot==22){p.closeInventory();return;}
            if(slot==18||slot==26){open(p,screen.index+(slot==18?-1:1));return;}
            var r=screen.rows.get(screen.index);
            if(slot==20 && screen.recipe==null){
                var ingredients=new ArrayList<String>();
                for(int i=0;i<9;i++){
                    var item=p.getInventory().getItem(i);
                    if(item==null||item.getType().isAir())continue;
                    if(app.id(item)!=null){
                        app.say(p,"Only vanilla materials","Уберите предметы NexItems из хотбара");return;
                    }
                    ingredients.add(item.getType().name());
                }
                screen.recipe=List.copyOf(ingredients);
                var preview=app.button(Material.LIME_DYE,app.tr(p,"Click again to apply","Нажмите ещё раз для сохранения"));
                var meta=preview.getItemMeta();
                meta.setLore(ingredients.isEmpty()?List.of(app.tr(p,"Disable crafting","Отключить крафт")):ingredients);
                preview.setItemMeta(meta);
                screen.inv.setItem(20,preview);
                return;
            }
            File file=new File(app.getDataFolder(),"config.yml");
            try {
                var yaml=new YamlConfiguration();
                yaml.load(file);
                if(!yaml.saveToString().equals(screen.revision)||!app.settings.saveToString().equals(screen.revision)){
                    app.say(p,"Config changed. Reopen editor.","Конфигурация изменилась. Откройте редактор заново.");p.closeInventory();return;
                }
                String prefix="items."+r.id()+".";
                if(slot==20){
                    yaml.set(prefix+"recipe",screen.recipe);
                } else if(slot==24){
                    var choices=List.of("speed","night_vision","fire_resistance","water_breathing","jump_boost","haste","regeneration");
                    int next=(choices.indexOf(r.effect().getKey().getKey())+1)%choices.size();
                    yaml.set(prefix+"effect",choices.get(next));
                } else if(slot==13){
                    String palette="abcdef6";
                    for(String key:List.of("name-en","name-ru")){
                        String name=yaml.getString(prefix+key,r.id());
                        int pos=name.startsWith("&")&&name.length()>1?palette.indexOf(name.charAt(1)):-1;
                        yaml.set(prefix+key,"&"+palette.charAt((pos+1)%palette.length())+name.replaceFirst("^&[a-fA-F0-9]",""));
                    }
                } else {
                    String key=prefix+(slot<13?"cooldown":"seconds");
                    yaml.set(key,Math.max(1,Math.min(86400,yaml.getInt(key,slot<13?r.cooldown():r.duration())+(slot==10||slot==15?-5:5))));
                }
                Path temp=file.toPath().resolveSibling("editor.tmp");
                yaml.save(temp.toFile());
                Files.copy(file.toPath(),file.toPath().resolveSibling("before-editor.yml"),StandardCopyOption.REPLACE_EXISTING);
                Files.move(temp,file.toPath(),StandardCopyOption.REPLACE_EXISTING);
                try {app.loadItems();}
                catch(Exception ex){Files.copy(file.toPath().resolveSibling("before-editor.yml"),file.toPath(),StandardCopyOption.REPLACE_EXISTING);throw ex;}
                app.getLogger().info(p.getName()+" edited "+r.id()+" slot="+slot);
                open(p,screen.index);
            } catch(Exception ex){
                app.getLogger().warning(ex.toString());
                app.say(p,"Edit failed","Изменение не сохранено");
            }
        });
    }
}
