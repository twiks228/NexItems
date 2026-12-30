package dev.nexitems;

import java.io.File;
import java.util.*;
import java.util.logging.Level;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.*;

public final class NexItems extends JavaPlugin implements Listener {
    record Relic(String id,String kind, Material base, String en, String ru, PotionEffectType effect,
                         int duration, int cooldown, List<Material> recipe) {}
    final Map<String,Relic> items = new LinkedHashMap<>();
    private NamespacedKey key;
    private String language;
    private int format;
    static final UUID PACK_ID=UUID.fromString("edae109c-197d-4973-b72b-afb44449a170");
    private final PackHost host=new PackHost();
    final Set<UUID> loaded=java.util.concurrent.ConcurrentHashMap.newKeySet();
    YamlConfiguration settings;
    private Workshop workshop;
    private Decor decor;
    private boolean ready;
    private final Set<UUID> waiting=new HashSet<>();
    private boolean models(Player p){return settings.getBoolean("manual-pack") || p!=null && loaded.contains(p.getUniqueId());}
    private void configureHost(){
        try{ host.configure(settings); }
        catch(Exception ex){getLogger().warning("HTTP: "+ex.getMessage());}
    }
    private void offer(Player p,boolean auto){
        try{
            if(!host.send(p,auto)&&!auto)say(p,"Check http.public-url or use a local pack","Проверьте http.public-url или поставьте ZIP вручную");
        }catch(Exception ex){getLogger().warning("Pack URL: "+ex.getMessage());}
    }
    @EventHandler public void join(org.bukkit.event.player.PlayerJoinEvent e){
        Player p=e.getPlayer();
        refresh(p);
        if(ready)offer(p,true);else waiting.add(p.getUniqueId());
    }
    @EventHandler public void quit(org.bukkit.event.player.PlayerQuitEvent e){
        loaded.remove(e.getPlayer().getUniqueId());waiting.remove(e.getPlayer().getUniqueId());
    }
    private void refresh(Player p){
        var inv=p.getInventory();
        for(int i=0;i<inv.getSize();i++){
            ItemStack item=inv.getItem(i);
            String name=id(item);
            if(name==null || !items.containsKey(name))continue;
            var meta=item.getItemMeta();
            meta.setItemModel(models(p)?new NamespacedKey(this,name):null);
            if(name.equals("aegis"))armor(meta,models(p));
            item.setItemMeta(meta);
            inv.setItem(i,item);
        }
    }
    @EventHandler public void status(org.bukkit.event.player.PlayerResourcePackStatusEvent e){
        if(!PACK_ID.equals(e.getID()))return;
        Player p=e.getPlayer();
        String status=e.getStatus().name();
        if(status.equals("ACCEPTED")||status.equals("DOWNLOADED"))return;
        if(status.equals("SUCCESSFULLY_LOADED"))loaded.add(p.getUniqueId());
        else {loaded.remove(p.getUniqueId());say(p,"Pack unavailable: "+status,"Пакет недоступен: "+status);}
        refresh(p);
        decor.show(p);
        if(p.getOpenInventory().getTopInventory().getHolder() instanceof Menu m)open(p,m.page);
    }
    boolean packing;

    private boolean russian(CommandSender sender) {
        if("auto".equals(language) && sender instanceof Player player){
            var mayak=Bukkit.getPluginManager().getPlugin("Mayak");
            if(mayak!=null && mayak.isEnabled())try{return !(boolean)mayak.getClass().getMethod("english",Player.class).invoke(mayak,player);}
            catch(ReflectiveOperationException ignored){}
        }
        return "ru".equals(language) || ("auto".equals(language) && sender instanceof Player p
            && p.getLocale().startsWith("ru"));
    }
    String tr(CommandSender s,String en,String ru) { return russian(s)?ru:en; }
    void say(CommandSender s,String en,String ru) {
        s.sendMessage("§3◆ §bNexItems §8› §f"+tr(s,en,ru));
    }
    private NamespacedKey recipeKey(String id){ return new NamespacedKey(this,"craft_"+id); }
    private static Material material(String name){
        var m=Material.matchMaterial(name);
        if(m==null || !m.isItem() || m.isAir()) throw new IllegalArgumentException("Invalid material "+name);
        return m;
    }
    private static int seconds(int n){
        if(n<1 || n>86400) throw new IllegalArgumentException("Expected 1..86400 seconds");
        return n;
    }
    @Override public void onEnable(){
        key=new NamespacedKey(this,"id");
        saveDefaultConfig();
        if(!new File(getDataFolder(),"equipment/aegis.png").exists())saveResource("equipment/aegis.png",false);
        for(String name:List.of("stool","reef","azure_ore","dawnblade")){
            String path="models/"+name+".json";
            if(!new File(getDataFolder(),path).exists())saveResource(path,false);
        }
        for(String id:List.of("tide","ember","gale","dusk","stool","reef","azure_ore","dawnblade","aegis")){
            String file="textures/"+id+".png";
            if(!new File(getDataFolder(),file).exists()) saveResource(file,false);
        }
        try { loadItems(); }
        catch(Exception ex){
            getLogger().log(Level.SEVERE,"Invalid NexItems configuration",ex);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        getServer().getPluginManager().registerEvents(this,this);
        configureHost();
        workshop=new Workshop(this);
        getServer().getPluginManager().registerEvents(workshop,this);
        getServer().getPluginManager().registerEvents(decor=new Decor(this),this);
        Bukkit.getScheduler().runTaskTimer(this,()->{
            for(Player player:Bukkit.getOnlinePlayers())if(models(player))decor.show(player);
        },30L,60L);
        for(Player p:Bukkit.getOnlinePlayers())waiting.add(p.getUniqueId());
        pack(null);
    }
    @Override public void onDisable(){
        host.close();
        for(String id:items.keySet()) Bukkit.removeRecipe(recipeKey(id));
        for(Player p:Bukkit.getOnlinePlayers()) if(p.getOpenInventory().getTopInventory().getHolder() instanceof Menu || p.getOpenInventory().getTopInventory().getHolder() instanceof Workshop.Screen) p.closeInventory();
    }
    void loadItems() throws Exception {
        var c=new YamlConfiguration();
        c.load(new File(getDataFolder(),"config.yml"));
        if(!c.contains("auto-format")){
            var defaults=YamlConfiguration.loadConfiguration(new java.io.InputStreamReader(getResource("config.yml"),java.nio.charset.StandardCharsets.UTF_8));
            for(String path:defaults.getKeys(true))if(!defaults.isConfigurationSection(path)&&!c.contains(path))c.set(path,defaults.get(path));
            c.set("auto-format",true);
            java.nio.file.Files.copy(new File(getDataFolder(),"config.yml").toPath(),new File(getDataFolder(),"before-1.1.yml").toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            c.save(new File(getDataFolder(),"config.yml"));
        }
        String lang=c.getString("language","auto");
        int version=c.getInt("pack-format");
        if(c.getBoolean("auto-format")){
            String mc=Bukkit.getBukkitVersion().split("-")[0];
            if(mc.startsWith("26.4"))version=104;
            else if(mc.equals("1.21.4"))version=46;
        }
        if(!Set.of("auto","ru","en").contains(lang)||version<46||version>1000)
            throw new IllegalArgumentException("language / pack-format");
        var section=Objects.requireNonNull(c.getConfigurationSection("items"),"items");
        Map<String,Relic> next=new LinkedHashMap<>();
        for(String id:section.getKeys(false)){
            if(!id.matches("[a-z0-9_]{1,48}")) throw new IllegalArgumentException(id);
            var row=Objects.requireNonNull(section.getConfigurationSection(id),id);
            var type=Registry.EFFECT.get(NamespacedKey.minecraft(row.getString("effect","speed")));
            var recipe=row.getStringList("recipe").stream().map(NexItems::material).toList();
            if(type==null || recipe.size()>9 || !new File(getDataFolder(),"textures/"+id+".png").isFile())
                throw new IllegalArgumentException("Check effect, recipe or PNG for "+id);
            String kind=row.getString("kind","relic");
            if(!Set.of("block","ore","furniture","armor","weapon","relic").contains(kind))throw new IllegalArgumentException(kind);
            Material base=material(row.getString("base","PAPER"));
            if(Set.of("furniture","ore","block").contains(kind)&&!base.isBlock())throw new IllegalArgumentException("Expected block: "+id);
            if(id.equals("aegis")&&base!=Material.DIAMOND_CHESTPLATE)throw new IllegalArgumentException("aegis base");
            next.put(id,new Relic(id,kind,base,row.getString("name-en",id),
                row.getString("name-ru",id),type,seconds(row.getInt("seconds",10)),seconds(row.getInt("cooldown",60)),recipe));
        }
        if(next.isEmpty()) throw new IllegalArgumentException("No items");
        var old=new LinkedHashMap<>(items);
        String previous=language;
        var prior=settings;
        settings=c;
        try {
            for(String id:old.keySet()) Bukkit.removeRecipe(recipeKey(id));
            language=lang;
            register(next);
        } catch(RuntimeException ex){
            for(String id:next.keySet()) Bukkit.removeRecipe(recipeKey(id));
            language=previous;settings=prior;
            register(old);
            throw ex;
        }
        items.clear();
        items.putAll(next);
        format=version;
    }
    private void register(Map<String,Relic> set){
        for(var r:set.values()){
            if(r.recipe.isEmpty()) continue;
            var recipe=new ShapelessRecipe(recipeKey(r.id),stack(r,null));
            r.recipe.forEach(recipe::addIngredient);
            if(!Bukkit.addRecipe(recipe)) throw new IllegalStateException("Recipe "+r.id);
        }
    }
    private void armor(org.bukkit.inventory.meta.ItemMeta meta,boolean enabled){
        var component=meta.getEquippable();
        component.setSlot(EquipmentSlot.CHEST);
        component.setModel(enabled?new NamespacedKey(this,"aegis"):NamespacedKey.minecraft("diamond"));
        meta.setEquippable(component);
    }
    ItemStack stack(Relic r,Player p){
        var out=new ItemStack(r.base);
        var meta=out.getItemMeta();
        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&',tr(p,r.en,r.ru)));
        if(models(p))meta.setItemModel(new NamespacedKey(this,r.id));
        if(r.id.equals("aegis"))armor(meta,models(p));
        if(r.kind.equals("weapon"))meta.addEnchant(org.bukkit.enchantments.Enchantment.SHARPNESS,3,true);
        if(r.kind.equals("armor"))meta.addEnchant(org.bukkit.enchantments.Enchantment.PROTECTION,3,true);
        meta.getPersistentDataContainer().set(key,PersistentDataType.STRING,r.id);
        if(r.kind.equals("relic"))meta.setLore(List.of("§8"+r.id,"§7"+tr(p,"Right click","ПКМ")+" §b• "+r.effect.getKey().getKey()+" "+r.duration+"s",
            "§7"+tr(p,"Cooldown","Перезарядка")+" §f"+r.cooldown+"s"));
        else meta.setLore(List.of("§8"+r.id,"§b"+r.kind));
        out.setItemMeta(meta);
        return out;
    }
    String id(ItemStack stack){
        if(stack==null || !stack.hasItemMeta()) return null;
        return stack.getItemMeta().getPersistentDataContainer().get(key,PersistentDataType.STRING);
    }
    @EventHandler(priority=EventPriority.HIGH)
    public void prepare(PrepareItemCraftEvent e){
        var inv=e.getInventory();
        for(var in:inv.getMatrix()) if(id(in)!=null){inv.setResult(null);return;}
        if(e.getRecipe() instanceof Keyed k && k.getKey().getNamespace().equals("nexitems")
            && e.getView().getPlayer() instanceof Player p){
            var r=items.get(id(e.getRecipe().getResult()));
            if(r!=null) inv.setResult(stack(r,p));
        }
    }
    @EventHandler(priority=EventPriority.HIGH)
    public void activate(PlayerInteractEvent e){
        if(!e.getAction().name().startsWith("RIGHT_CLICK")) return;
        var r=items.get(id(e.getItem()));
        if(r==null || !r.kind.equals("relic") || e.useItemInHand()==Event.Result.DENY) return;
        e.setCancelled(true);
        var p=e.getPlayer();
        if(e.getHand()!=EquipmentSlot.HAND || !allowed(p,"use")) return;
        String permission=settings.getString("items."+r.id+".permission","");
        if(!permission.isBlank()&&!p.hasPermission(permission)){say(p,"Requires "+permission,"Нужно право "+permission);return;}
        var timer=new NamespacedKey(this,"ready_"+r.id);
        var data=p.getPersistentDataContainer();
        long now=System.currentTimeMillis();
        long left=data.getOrDefault(timer,PersistentDataType.LONG,0L)-now;
        if(left>0){
            String time=((left+999)/1000)+"s";
            say(p,"Ready in "+time,"До активации "+time);
            return;
        }
        if(!p.addPotionEffect(new PotionEffect(r.effect,r.duration*20,0))){
            say(p,"Effect already active","Эффект уже активен"); return;
        }
        data.set(timer,PersistentDataType.LONG,now+r.cooldown*1000L);
        p.playSound(p.getLocation(),Sound.BLOCK_AMETHYST_BLOCK_CHIME,0.8f,1.3f);
        p.spawnParticle(Particle.END_ROD,p.getLocation().add(0,1,0),12,0.4,0.5,0.4,0.02);
    }
    private static final class Menu implements InventoryHolder {
        final Inventory inventory;
        final int page;
        final List<Relic> entries;
        Menu(int page,List<Relic> entries,String title){
            this.page=page;
            this.entries=entries;
            inventory=Bukkit.createInventory(this,54,title);
        }
        public Inventory getInventory(){return inventory;}
    }
    ItemStack button(Material m,String text){
        var icon=new ItemStack(m);
        var meta=icon.getItemMeta();
        meta.setDisplayName("§b"+text);
        icon.setItemMeta(meta);
        return icon;
    }
    private void open(Player p,int page){
        if(!allowed(p,"catalog") || page<0 || page*45>=items.size()) return;
        var menu=new Menu(page,items.values().stream().skip(page*45L).limit(45).toList(),
            "§3NexItems §8• "+tr(p,"Relics","Реликвии")+" "+(page+1)+"/"+((items.size()+44)/45));
        var inv=menu.inventory;
        int i=0;
        for(var r:menu.entries){
            var icon=stack(r,p);
            var meta=icon.getItemMeta();
            var lore=new ArrayList<>(meta.getLore());
            lore.add("§6"+tr(p,"Shapeless recipe","Крафт без формы"));
            if(r.recipe.isEmpty()) lore.add("§7"+tr(p,"Admin only","Только выдача"));
            for(var mat:r.recipe) lore.add("§7 • "+mat.name());
            meta.setLore(lore);
            icon.setItemMeta(meta);
            inv.setItem(i++,icon);
        }
        if(page>0) inv.setItem(45,button(Material.ARROW,tr(p,"Back","Назад")));
        if(p.hasPermission("nexitems.edit"))inv.setItem(47,button(Material.ANVIL,tr(p,"Edit • /ni edit","Редактор • /ni edit")));
        inv.setItem(51,button(Material.PAINTING,tr(p,"Load pack","Загрузить пакет")));
        inv.setItem(49,button(Material.BARRIER,tr(p,"Close","Закрыть")));
        if((page+1)*45<items.size()) inv.setItem(53,button(Material.ARROW,tr(p,"Next","Далее")));
        p.openInventory(inv);
    }
    @EventHandler public void drag(InventoryDragEvent e){
        if(e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }
    @EventHandler public void click(InventoryClickEvent e){
        if(!(e.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        e.setCancelled(true);
        int slot=e.getRawSlot();
        if(!(e.getWhoClicked() instanceof Player p) || e.getClick()!=ClickType.LEFT ||
            (slot!=45 && slot!=47 && slot!=51 && slot!=49 && slot!=53) || menu.inventory.getItem(slot)==null) return;
        Bukkit.getScheduler().runTask(this,()->{
            if(!p.isOnline() || p.getOpenInventory().getTopInventory().getHolder()!=menu) return;
            if(slot==47)workshop.open(p,0);else if(slot==51){p.closeInventory();offer(p,false);}else if(slot==49) p.closeInventory(); else open(p,menu.page+(slot==45?-1:1));
        });
    }
    void pack(CommandSender sender){
        if(packing){ if(sender!=null) say(sender,"Build in progress","Сборка уже идёт"); return; }
        packing=true;
        var ids=List.copyOf(items.keySet());
        var folder=getDataFolder().toPath();
        int version=format;
        Bukkit.getScheduler().runTaskAsynchronously(this,()->{
            PackHost.Bundle result=null;
            try { Pack.build(folder,version,ids); result=PackHost.read(folder.resolve("NexItems-"+version+".zip")); }
            catch(Exception ex){getLogger().log(Level.SEVERE,"Resource pack failed",ex);}
            var built=result; boolean success=built!=null;
            if(isEnabled()) Bukkit.getScheduler().runTask(this,()->{
                packing=false;
                if(success){
                    host.publish(built);
                    ready=true;
                    getLogger().info("Pack "+version+" SHA-1 "+built.tag());
                    for(UUID id:waiting){Player player=Bukkit.getPlayer(id);if(player!=null)offer(player,true);}
                    waiting.clear();
                }
                String name="NexItems-"+version+".zip";
                if(sender!=null) say(sender,success?"Built "+name:"Build failed, see log",
                    success?"Собран "+name:"Ошибка сборки, проверьте журнал");
            });
        });
    }
    private boolean allowed(CommandSender s,String node){
        if(s.hasPermission("nexitems."+node)) return true;
        say(s,"No permission","Нет прав");
        return false;
    }
    @Override public boolean onCommand(CommandSender s,Command cmd,String label,String[] a){
        String sub=a.length==0?"catalog":a[0].toLowerCase(Locale.ROOT);
        switch(sub){
            case "help" -> {
                if(s.hasPermission("nexitems.catalog")){
                    say(s,"/ni • Browse items and recipes","/ni • Каталог и рецепты");
                    say(s,"/ni download • Request textures","/ni download • Запросить текстуры");
                }
                if(s.hasPermission("nexitems.emoji"))say(s,"/ni emoji • Copy symbols","/ni emoji • Скопировать значки");
                if(s.hasPermission("nexitems.edit"))say(s,"/ni edit • Edit recipes, colors and timers","/ni edit • Рецепты, цвета и таймеры");
                if(s.hasPermission("nexitems.give"))say(s,"/ni give Steve tide 1 • Give a relic","/ni give Steve tide 1 • Выдать реликвию");
                if(s.hasPermission("nexitems.admin")){
                    say(s,"/ni reload • Reload settings","/ni reload • Перечитать настройки");
                    say(s,"/ni pack • Rebuild resource pack","/ni pack • Собрать ресурспак");
                }
            }
            case "catalog" -> {if(s instanceof Player p) open(p,0);else say(s,"Players only","Только для игроков");}
            case "edit" -> {if(s instanceof Player p && allowed(s,"edit"))workshop.open(p,0);}
            case "download" -> {if(s instanceof Player p && allowed(s,"catalog"))offer(p,false);}
            case "emoji" -> {if(s instanceof Player p && allowed(s,"emoji"))workshop.emoji(p);}
            case "pack" -> {if(allowed(s,"admin"))pack(s);}
            case "reload" -> {
                if(!allowed(s,"admin")) return true;
                if(packing){say(s,"Wait for the pack","Дождитесь сборки");return true;}
                try {loadItems();configureHost();for(Player player:Bukkit.getOnlinePlayers())refresh(player);say(s,"Reloaded","Настройки обновлены");pack(s);}
                catch(Exception ex){
                    getLogger().log(Level.SEVERE,"Reload failed",ex);
                    say(s,"Reload failed, see log","Ошибка загрузки, проверьте журнал");
                }
            }
            case "give" -> {
                if(!allowed(s,"give")) return true;
                if(a.length<3 || a.length>4 || !items.containsKey(a[2])){
                    say(s,"/ni give <player> <id> [amount]","/ni give <ник> <id> [количество]");return true;
                }
                Player p=Bukkit.getPlayerExact(a[1]);
                if(p==null){say(s,"Player offline","Игрок не в сети");return true;}
                ItemStack gift=stack(items.get(a[2]),p);
                int n=a.length==3?1:a[3].matches("[0-9]{1,2}")?Integer.parseInt(a[3]):0;
                if(n<1 || n>gift.getMaxStackSize()){say(s,"Invalid stack size","Недопустимый размер стака");return true;}
                if(p.getInventory().firstEmpty()<0){say(s,"Free a slot first","Нужен свободный слот");return true;}
                gift.setAmount(n);
                p.getInventory().setItem(p.getInventory().firstEmpty(),gift);
                say(s,"Given to "+p.getName(),"Выдано игроку "+p.getName());
            }
            default -> say(s,"Try /ni help","Подсказки — /ni help");
        }
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender s,Command c,String label,String[] a){
        List<String> options=new ArrayList<>();
        if(a.length==1){options.add("help");
            if(s.hasPermission("nexitems.catalog")) options.addAll(List.of("catalog","download"));
            if(s.hasPermission("nexitems.edit"))options.add("edit");
            if(s.hasPermission("nexitems.emoji"))options.add("emoji");
            if(s.hasPermission("nexitems.admin")) options.addAll(List.of("pack","reload"));
            if(s.hasPermission("nexitems.give")) options.add("give");
        } else if(a[0].equalsIgnoreCase("give") && s.hasPermission("nexitems.give")){
            if(a.length==2) for(Player p:Bukkit.getOnlinePlayers()){
                if(!(s instanceof Player user) || user.canSee(p)) options.add(p.getName());
            }
            if(a.length==3) options.addAll(items.keySet());
        }
        return options.stream().filter(x->x.toLowerCase(Locale.ROOT).startsWith(a[a.length-1].toLowerCase(Locale.ROOT))).toList();
    }
}

