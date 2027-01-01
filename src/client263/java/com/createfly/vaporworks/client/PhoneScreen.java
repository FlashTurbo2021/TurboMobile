package com.createfly.vaporworks.client;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import com.createfly.vaporworks.*;
import com.createfly.vaporworks.clientonly.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;
import com.mojang.blaze3d.platform.InputConstants;

public final class PhoneScreen extends Screen {
    private PhoneData.Snapshot data;
    private boolean locked=true,settingPin,chatTools;
    private String lockMode="lock",pinDraft="",lockHint="";


    private final String installedVersion=net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("vaporworks").orElseThrow().getMetadata().getVersion().getFriendlyString();
    private final String updateTarget=installedVersion.contains("mc26.3")?"26.3":"1.21.11";
    private final boolean authorEdition=installedVersion.contains("-author");
    private UpdateFeed.State updateView;
    private static String lastUpdateNotice="";
    private boolean updateNotified;
    private UpdateFeed.Release selectedRelease;
    private void openUpdateDownload(String url){
        minecraft.keyboardHandler.setClipboard(url);
        if (handDisplay) {
            status("Ссылка скачивания скопирована");
            return;
        }
        try{if(java.awt.Desktop.isDesktopSupported())java.awt.Desktop.getDesktop().browse(java.net.URI.create(url));else status("Ссылка скачивания скопирована");}catch(Exception e){status("Ссылка скачивания скопирована");}
    }
    private String relayAddressDraft;
    private String relayBackupDraft;
    private boolean numberService;
    private EditBox numberField;
    private PhoneButton dialButton;
    private String ownNumber="",numberDraft="",memberDraft="",selectedOrganization="",numberBack="phone";
    private JsonArray organizations=new JsonArray();

    void refreshNumberDirectory(){
        var directory=RelayClient.phoneDirectory();
        boolean supported=directory.has("number");
        String currentNumber=supported?directory.get("number").getAsString():"";
        var currentOrgs=supported?directory.getAsJsonArray("organizations"):new JsonArray();
        boolean changed=numberService!=supported||!ownNumber.equals(currentNumber)||!organizations.equals(currentOrgs);
        numberService=supported;
        ownNumber=currentNumber;
        organizations=currentOrgs;
        if(!changed)return;
        if(app.equals("organization")&&selectedOrganization()==null){
            go("numbers");
        }else if(app.equals("phone")||app.equals("contacts")||app.equals("numbers")||app.equals("organization")){
            rebuildWidgets();
        }
    }

    private JsonObject selectedOrganization(){
        for(var entry:organizations){
            var org=entry.getAsJsonObject();
            if(org.get("id").getAsString().equals(selectedOrganization))return org;
        }
        return null;
    }

    private void dialNumber(String number){
        String error=VoiceBridgeCalls.dialNumber(number);
        if(!error.isEmpty())status(error);
    }

    public void numberFeedback(String message){status(message);}

    private void saveNumberContact(String number){
        if(number.isBlank()){status("Введи номер");return;}
        var request=new JsonObject();
        request.addProperty("op","phone_save_contact");
        request.addProperty("number",number);
        if(!RelayClient.enqueue(request))status(RelayClient.status);
    }

    private void updateOrganization(String action,String member){
        var request=new JsonObject();
        request.addProperty("op","phone_members");
        request.addProperty("org",selectedOrganization);
        request.addProperty("action",action);
        request.addProperty(action.equals("add")?"memberNick":"member",member);
        if(!RelayClient.enqueue(request))status(RelayClient.status);
    }

    private void numberWidgets(int x,int y,int w){
        var number=discField(x,y,w,128,numberDraft,"Номер абонента");
        numberField=number;
        number.setResponder(value->numberDraft=value);
        dialButton=button("Позвонить",x,y+30,w,28,()->dialNumber(number.getValue()));
        dialButton.active=numberService;
        button("Сохранить в контакты",x,y+62,w,28,()->saveNumberContact(number.getValue())).active=numberService;
        var rows=new ArrayList<PhoneScrollList.Row>();
        String personal=ownNumber.isEmpty()?"Номер ещё не назначен":ownNumber;
        rows.add(new PhoneScrollList.Row("Мой номер",personal,"",0,
            ownNumber.isEmpty()?"":"Копировать",!ownNumber.isEmpty(),()->minecraft.keyboardHandler.setClipboard(ownNumber),"",null));
        for(var entry:organizations){
            var org=entry.getAsJsonObject();
            rows.add(new PhoneScrollList.Row(org.get("name").getAsString(),org.get("number").getAsString(),"",0,
                "Открыть",true,()->{
                    selectedOrganization=org.get("id").getAsString();
                    memberDraft="";
                    listPositions.remove("organization");
                    go("organization");
                },"",null));
        }
        scrollList(rows,y+100,64);
    }

    private void organizationWidgets(int x,int y,int w){
        var org=selectedOrganization();
        if(org==null)return;
        String number=org.get("number").getAsString();
        var rows=new ArrayList<PhoneScrollList.Row>();
        rows.add(new PhoneScrollList.Row(org.get("name").getAsString(),number,"",0,"Позвонить",true,()->dialNumber(number),"",null));
        rows.add(new PhoneScrollList.Row(org.get("leaderNick").getAsString(),"Глава организации","",0,"",false,()->{},"",null));
        boolean manages=org.has("members");
        if(manages){
            var field=discField(x,y,w,32,memberDraft,"Ник игрока");
            field.setResponder(value->memberDraft=value);
            button("Добавить участника",x,y+28,w,28,()->updateOrganization("add",field.getValue()));
            for(var entry:org.getAsJsonArray("members")){
                var member=entry.getAsJsonObject();
                rows.add(new PhoneScrollList.Row(member.get("nick").getAsString(),"Участник","",0,"Удалить",true,
                    ()->updateOrganization("remove",member.get("account").getAsString()),"",null));
            }
        }
        scrollList(rows,y+(manages?66:0),64);
    }
    private long biometricAt,openedAt=System.currentTimeMillis(),appAt,closingAt,pageAt;
    private int previousHome = -1;
    private float pageFrom;
    private boolean lockGesture;
    private double lockDownX,lockDownY;
    private boolean lockVisible(){return locked&&comms.phase().equals("idle");}
    private float opening(){return PhoneLock.ease((System.currentTimeMillis()-openedAt)/(hardware==null?350.0:700.0));}
    private float pageShift(){
        if(homeGesture&&draggedHome.isEmpty()&&Math.abs(homePointerX-homeDownX)>10)return (float)Math.clamp(homePointerX-homeDownX,-pw,pw);
        return pageFrom*(1-PhoneLock.ease((System.currentTimeMillis()-pageAt)/300.0));
    }
    private PhoneHandMode.App handApp;
    private boolean handLaunchPending;
    private boolean fromHand;
    private boolean handDisplay;
    private boolean handCallOnly;
    private PhoneHandMode.HeldPhone heldPhone;

    boolean handDisplay() { return handDisplay; }
    boolean typingInBrowser() { return webOpen() && webFocus; }

    void handDisplay(boolean value) {
        if (doomMouse) doomCapture(false);
        handDisplay = value;
        if (value) doomFullscreen = false;
        if (browser != null) browser.keyboardOnly(value);
        if (value && foldable == PhoneFold.FLIP && !fromHand) {
            handsetUnfolded = true;
            hingeAt = 0;
        }
        if (minecraft != null) {
            if (minecraft.gui.screen() == this) {
                if (value) minecraft.mouseHandler.grabMouse();
                else minecraft.mouseHandler.releaseMouse();
            }
            rebuildWidgets();
        }
    }

    int handWidth() { return pw; }
    int handHeight() { return flipCover() ? PhoneFold.DISPLAY_HEIGHT / 2 : ph; }

    void extractHandDisplay(GuiGraphicsExtractor graphics) {
        var mc = minecraft;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        graphics.pose().pushMatrix();
        graphics.pose().translate(-left, -top);
        if (flipCover()) renderFlipExterior(graphics,left+pw/2,top,1);
        else renderPhoneFace(graphics,-10000,-10000,partial,true);
        graphics.pose().popMatrix();
    }


    void openFromHand(PhoneHandMode.App target, PhoneHandMode.HeldPhone phone) {
        fromHand = true;
        homeGroup = PhoneHandMode.group();
        heldPhone = phone;
        handApp = target;
        if (theme.pinHash.isEmpty() || PhoneHandMode.unlocked(theme.pinHash)) {
            locked = false;
            handLaunchPending = true;
        } else {
            lockMode = "pin";
        }
    }

    void openCallFromHand() {
        openFromHand(null, null);
        handCallOnly = true;
        handDisplay(true);
    }

    private void launchHandApp() {
        var next = handApp;
        handApp = null;
        handLaunchPending = false;
        if (next != null) launchApp(next.id(), next.slot());
    }

    private void unlock(){
        locked=false;lockMode="lock";pinDraft="";appAt=System.currentTimeMillis();
        if (fromHand) PhoneHandMode.markUnlocked(theme.pinHash);
        rebuildWidgets();
        launchHandApp();
    }
    private void unlockGesture(){
        if(theme.pinHash.isEmpty()){unlock();return;}
        showPin();
    }
    private void showPin(){cancelCamera();pinDraft="";lockMode="pin";rebuildWidgets();}
    private void biometric(String mode){
        if(!theme.fingerprint()||theme.pinHash.isEmpty()||!theme.biometricOwner()){showPin();return;}
        pinDraft="";lockHint="";lockMode=mode;biometricAt=System.currentTimeMillis();
        rebuildWidgets();
    }
    private void pinDigit(String digit){
        if(digit.equals("⌫")){if(!pinDraft.isEmpty())pinDraft=pinDraft.substring(0,pinDraft.length()-1);return;}
        if(pinDraft.length()>=4)return;pinDraft+=digit;lockHint="";
        if(pinDraft.length()==4){if(settingPin){theme.pinHash=PhoneLock.hash(pinDraft);theme.bindOwner();theme.save();pinDraft="";settingPin=false;go("security");status("PIN установлен");}
            else if(PhoneLock.accepts(theme.pinHash,pinDraft))unlock();else{pinDraft="";lockHint="Неверный PIN. Попробуйте ещё раз";}}
    }
    private void pinPad(boolean setup){
        int yy=top+190,keyLeft=left+(pw-166)/2;for(int i=0;i<10;i++){String digit=""+(i==9?0:i+1);int col=i==9?1:i%3,row=i==9?3:i/3;
            button(digit,keyLeft+col*60,yy+row*50,46,46,()->pinDigit(digit)).keypad(setup?theme.text():0xffffffff);}
        button("",keyLeft+120,yy+150,46,46,()->pinDigit("⌫")).backspace();
        button("Отмена",left+45,top+ph-40,pw-90,24,()->{pinDraft="";if(setup){settingPin=false;go("security");}else{lockMode="lock";rebuildWidgets();}}).transparent();
    }
    private void lockWidgets(){
        if(lockMode.equals("pin")){pinPad(false);return;}
        if(lockMode.equals("finger")){
            button(theme.pinHash.isEmpty()?"Отмена":"Ввести PIN",left+48,top+ph-60,pw-96,28,this::showPin).transparent();return;
        }
        if(!theme.pinHash.isEmpty()&&theme.fingerprint())
            button("Отпечаток",left+pw/2-23,top+ph-132,46,46,()->biometric("finger")).glyph("fingerprint",0x25ffffff);
    }
    private void lockRender(GuiGraphicsExtractor g){
        int x=left+22,w=pw-44;
        if(lockMode.equals("pin")){
            center(g,"Введите PIN",top+91,0xffffffff);center(g,"Ваш телефон",top+113,0xffd5dff3);
            for(int i=0;i<4;i++)PhoneButton.rounded(g,left+pw/2-28+i*17,top+151,7,7,4,i<pinDraft.length()?0xffffffff:0x55ffffff);
            if(!lockHint.isEmpty())PhoneTypography.centered(g,font,lockHint,left+pw/2,top+169,9,pw-36,0xffffb3bf);return;
        }
        if(lockMode.equals("finger")){
            int cx=left+pw/2,cy=top+ph-109;
            float progress=Math.clamp((System.currentTimeMillis()-biometricAt)/280f,0,1);
            PhoneButton.circle(g,cx-25,cy-25,50,0x35ffffff);
            PhoneIcons.draw(g,"fingerprint",cx,cy,34,0xffffffff);
            PhoneButton.rounded(g,cx-18,cy+21,Math.max(1,(int)(36*progress)),2,1,0xffa9ffd9);
            center(g,"Распознавание отпечатка…",cy-43,0xffe3edff);
        }
        if(lockMode.equals("lock"))center(g,"Проведите вверх",top+ph-48,0xffd5dff3);
        PhoneIcons.draw(g,"lock",left+pw/2,top+59,16,0xffe3edff);
        PhoneStyle.clock(g,font,theme.device,LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),left+(pw-Math.round(font.width(PhoneTheme.label(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))))*4.3f))/2,top+86,4.3f,0xffffffff);
        center(g,LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM",Locale.forLanguageTag("ru"))),top+141,0xffe3edff);
        if(!lockHint.isEmpty()){var lines=font.split(PhoneTheme.label(lockHint),w);int y=top+263;for(var line:lines){PhoneTypography.draw(g,font,line,x,y,0xffffc5d0);y+=12;}}
    }
    private void renderHomePage(GuiGraphicsExtractor g, PhoneLauncherGrid grid, int view, float offset, int hiddenSlot) {
        g.pose().pushMatrix();
        g.pose().translate(offset, 0);
        for (String id : homeApps()) {
            Integer slot = theme.appSlots.get(id);
            if (slot == null || PhoneHomeLayout.dock(slot) || !grid.visible(slot, view)
                    || id.equals(draggedHome) || slot == hiddenSlot) continue;
            drawLauncherIcon(g, grid, id, slot);
        }
        g.pose().popMatrix();
    }

    private void drawLauncherIcon(GuiGraphicsExtractor g, PhoneLauncherGrid grid, String id, int slot) {
        if (PhoneLauncherGrid.dock(slot)) {
            PhoneButton.appTile(g, appIcon(id), appColor(id), grid.tileX(slot), grid.cellY(slot), grid.tileSize(slot), false);
        } else {
            PhoneButton.drawApp(g, font, appTitle(id), appIcon(id), appColor(id),
                    grid.cellX(slot), grid.cellY(slot), grid.cell(), grid.buttonHeight(), false);
        }
    }

    private PhoneGame game;
    private boolean mergeSwipe;private double mergeDownX,mergeDownY;
    private PhoneDoom doom;
    private PhoneBrowser browser;
    private EditBox browserAddress;
    private boolean webFocus,webPressed,webMenu,webTextInput;
    private void webTextFocus(boolean active){if(webTextInput==active||minecraft==null)return;webTextInput=active;minecraft.onTextInputFocusChange(this,active);}
    private void syncWebTextFocus(){webTextFocus(webOpen()&&webFocus&&(browserAddress==null||!browserAddress.isFocused())&&closingAt==0);}
    
    private double webWheel;
    private int webPixelScale=3;
    private static boolean webApp(String id){return Set.of("browser","neftgames","youtube","tiktok","twitch","kick").contains(id);}
    private boolean webOpen(){return browser!=null&&webApp(app)&&!lockVisible()&&comms.phase().equals("idle");}
    private int webLeft(){return 6;}
    private int webWidth(){return pw-2*webLeft();}
    private boolean webInside(double x,double y){return browser!=null&&!browser.homePage()&&x>=left+webLeft()&&x<left+webLeft()+webWidth()&&y>=top+webTop()&&y<top+webTop()+webHeight();}
    private int webPressedButton;
    private int webButton(int button){return button==InputConstants.MOUSE_BUTTON_LEFT?0:button==InputConstants.MOUSE_BUTTON_RIGHT?1:2;}
    private int webX(double x){return (int)((x-left-webLeft())*webPixelScale);}
    private int webY(double y){return (int)((y-top-webTop())*webPixelScale);}
    private void browserNavigate(){if(browser!=null&&browserAddress!=null){browser.navigate(browserAddress.getValue());browserAddress.setFocused(false);webFocus=true;rebuildWidgets();syncWebTextFocus();}}
    private boolean doomMouse;
    public boolean doomMouseCaptured(){return doomMouse&&doom!=null&&app.equals("doom")&&!lockVisible()&&closingAt==0;}
    public void doomMouseMotion(double dx){if(doomMouseCaptured())doom.mouse(dx);}
    private void doomCapture(boolean capture){
        doomMouse=capture;
        if(doom!=null)doom.releaseKeys();
        if (handDisplay) return;
        var window=minecraft.getWindow();
        minecraft.mouseHandler.setIgnoreFirstMove();
        if(capture)InputConstants.grabMouse(window,window.getScreenWidth()/2.0,window.getScreenHeight()/2.0);
        else{InputConstants.releaseMouse(window,window.getScreenWidth()/2.0,window.getScreenHeight()/2.0);minecraft.mouseHandler.setIgnoreFirstMove();}
    }
    private int gameDialogState=-1;
    private int homeGroup,installTicks;
    private String pressedHome="",draggedHome="";
    private int pressedHomeSlot = -1;
    private List<String> recentDock = List.of();
    private double homeDownX,homeDownY,homePointerX,homePointerY;
    private long homeDownAt,homeEdgeAt,homeWheelAt;
    private boolean homeGesture;
    private boolean homeMenu, wallpaperFromHome;
    private int homeMenuX, homeMenuY;
    private static final String[] CORE_TITLES={"Телефон","Макс","Галерея","Контакты","Долберис","Play Маркет","Диски","Казино","Telegram","VPN","Настройки","Часы","Идеи"};
    private static final int[] CORE_COLORS={0xff38b983,0xff417cf1,0xffef648f,0xffe8a646,0xffe561a7,0xff37ae93,0xff409eae,0xff986be1,0xff299ed8,0xff36ae98,0xff71839f,0xff39496c,0xff8261a8};
    private String appIcon(String id){return id.equals("camera")?"photo":id.startsWith("game_")?id.substring(5):id;}
    private static final List<String> CORE_IDS=List.of("phone","max","gallery","contacts","shop","market","discs","casino","telegram","vpn","settings","clock","ideas");
    private static final List<String> DOWNLOADS=List.of("solitaire","durak","four",BoardGameRelay.TIC_TAC_TOE,BoardGameRelay.BATTLESHIP,BoardGameRelay.CHESS,BoardGameRelay.COLOR_CARDS,PocketPet.APP,"music","discs","casino","telegram","vpn","game_blockblast","game_tetris","game_snake","game_mines","game_2048","game_sudoku","game_dino","game_bird","game_bubbles","game_courier","doom","browser","neftgames","youtube","tiktok","twitch","kick");
    private enum MarketCategory {
        ALL("Все"), GAMES("Игры"), MEDIA("Медиа"), SERVICES("Сервисы");

        final String label;
        MarketCategory(String label) { this.label = label; }

        boolean includes(String id) { return this == ALL || this == categoryOf(id); }

        private static MarketCategory categoryOf(String id) {
            return switch (id) {
                case "solitaire", "durak", "four", BoardGameRelay.TIC_TAC_TOE, BoardGameRelay.BATTLESHIP,
                        BoardGameRelay.CHESS, BoardGameRelay.COLOR_CARDS, PocketPet.APP, "casino", "doom", "neftgames" -> GAMES;
                case "music", "discs", "youtube", "tiktok", "twitch", "kick" -> MEDIA;
                default -> id.startsWith("game_") ? GAMES : SERVICES;
            };
        }
    }

    private MarketCategory marketCategory = MarketCategory.ALL;
    private final Map<String,PhoneScrollList.Position> listPositions=new HashMap<>();
    private net.minecraft.client.gui.components.AbstractWidget scrollPanel;

    private PhoneSolitaire solitaire;
    private long solitaireWonAt;
    private static final int[] SOLITAIRE_CONFETTI = {0xffffcf71, 0xff81e8b9, 0xfff98592, 0xffa4caff, 0xfffaf3d1};
    private PhoneDurak.State cardsState=new PhoneDurak.State(List.of(),null,"");
    private int selectedColumn=-2,selectedIndex,cardTarget,handPage,botCount=1;
    private long cardsPoll;
    public void acceptCards(PhoneDurak.State state){
        boolean changed=!java.util.Objects.equals(cardsState,state);cardsState=state;
        if(state.game()!=null)cardTarget=PhoneDurakGame.defenseTarget(state.game(),cardTarget);else cardTarget=-1;
        if(!state.error().isEmpty())status(state.error());
        if(changed&&app.equals("durak"))rebuildWidgets();
    }
    private void cardsAction(String op,String room,int value){cardsPoll=System.currentTimeMillis();request("durak",op,room,value);}
    private boolean moveSolitaire(int destination, boolean foundation) {
        if (selectedColumn == -2 || !solitaire.move(selectedColumn, selectedIndex, destination, foundation)) return false;
        selectedColumn = -2;
        if (solitaire.won()) solitaireWonAt = System.nanoTime();
        return true;
    }
    private void solitairePick(int column,int index){
        if(!moveSolitaire(column,false)){selectedColumn=column;selectedIndex=index;}
        rebuildWidgets();
    }
    private boolean solitaireDragging,solitaireRepeat;private double solitaireX,solitaireY,solitaireDownX,solitaireDownY;
    private void solitaireHome(){
        if(selectedColumn==-2){status("Сначала выберите карту");return;}
        var from=selectedColumn<0?solitaire.waste:solitaire.columns.get(selectedColumn);
        if(selectedIndex<0||selectedIndex>=from.size()||!moveSolitaire(from.get(selectedIndex)/13,true))status("В дом: туз, затем карты той же масти по порядку");
        rebuildWidgets();
    }
    private boolean solitaireDown(double px,double py){
        int x=left+16,y=top+81;
        if(py>=y&&py<y+38&&px>=x+87&&px<x+203){int suit=(int)(px-x-87)/29;if(!moveSolitaire(suit,true))status("В дом: начиная с туза, по масти");rebuildWidgets();return true;}
        int source=-2,index=-1;
        if(px>=x+29&&px<x+54&&py>=y&&py<y+38&&!solitaire.waste.isEmpty()){source=-1;index=solitaire.waste.size()-1;}
        if(px>=x&&px<x+203&&py>=y+55&&py<top+ph-95){
            int col=(int)(px-x)/29;if(col>=7||px-x-col*29>=25)return false;var stack=solitaire.columns.get(col);
            if(selectedColumn!=col&&moveSolitaire(col,false)){rebuildWidgets();return true;}
            if(!stack.isEmpty()){int n=Math.min(stack.size()-1,(int)(py-y-55)/tableauStep());if(n>=solitaire.hidden[col]&&py<y+55+(stack.size()-1)*tableauStep()+38){source=col;index=n;}}
        }
        if(source==-2)return false;
        solitaireRepeat=selectedColumn==source&&selectedIndex==index;selectedColumn=source;selectedIndex=index;
        solitaireDragging=true;solitaireX=solitaireDownX=px;solitaireY=solitaireDownY=py;rebuildWidgets();return true;
    }
    private void solitaireDrop(double px,double py){
        solitaireDragging=false;int x=left+16,y=top+81;
        if(Math.hypot(px-solitaireDownX,py-solitaireDownY)<5){if(solitaireRepeat)solitaireHome();return;}
        boolean moved=false;
        if(py>=y&&py<y+38&&px>=x+87&&px<x+203)moved=moveSolitaire((int)(px-x-87)/29,true);
        else if(px>=x&&px<x+203&&py>=y+55&&py<top+ph-95)moved=moveSolitaire((int)(px-x)/29,false);
        if(!moved)status("Чередуйте цвета и кладите меньшую карту на большую. Пусто — только король");rebuildWidgets();
    }
    private int tableauStep(){int max=solitaire.columns.stream().mapToInt(List::size).max().orElse(1);return Math.min(15,Math.max(5,160/Math.max(1,max-1)));}
    private PhoneButton cardHit(int x,int y,int w,int h,Runnable action){return button("",x,y,w,h,action).hitOnly();}
    private void cardsWidgets(){
        int x=left+16,y=top+81,w=pw-32;
        if(app.equals("solitaire")){
            if(solitaire==null)solitaire=new PhoneSolitaire();
            cardHit(x,y,25,38,()->{solitaire.draw();selectedColumn=-2;rebuildWidgets();});
            cardHit(x+29,y,25,38,()->{if(!solitaire.waste.isEmpty()){selectedColumn=-1;selectedIndex=solitaire.waste.size()-1;rebuildWidgets();}});
            for(int suit=0;suit<4;suit++){final int dest=suit;cardHit(x+87+suit*29,y,25,38,()->{if(moveSolitaire(dest,true))rebuildWidgets();});}
            int step=tableauStep();for(int col=0;col<7;col++){final int c=col;var stack=solitaire.columns.get(col);if(stack.isEmpty())cardHit(x+col*29,y+55,25,38,()->solitairePick(c,0));
                for(int n=solitaire.hidden[col];n<stack.size();n++){final int index=n;cardHit(x+col*29,y+55+n*step,25,n==stack.size()-1?38:step,()->solitairePick(c,index));}}
            button("Отмена",x,top+ph-69,(w-8)/3,25,()->{solitaire.undo();selectedColumn=-2;rebuildWidgets();});
            button("В дом",x+(w+4)/3,top+ph-69,(w-8)/3,25,this::solitaireHome);
            button("Заново",x+2*(w+4)/3,top+ph-69,(w-8)/3,25,()->{solitaire=new PhoneSolitaire();selectedColumn=-2;rebuildWidgets();});return;
        }
        var game=cardsState.game();
        if(game==null){
            button("Ботов: "+botCount,x,y,w,26,()->{botCount=botCount%5+1;rebuildWidgets();});
            button("Играть с ботами",x,y+33,w,28,()->cardsAction("bots","",botCount));
            button("Создать онлайн-стол",x,y+66,w,28,()->cardsAction("online","",0));
            button("Обновить онлайн-столы",x,y+99,w,28,()->cardsAction("list","",0));

            var rows=new ArrayList<PhoneScrollList.Row>();for(var room:cardsState.rooms())rows.add(new PhoneScrollList.Row(room.name(),room.players()+" / 6 игроков","durak",0xffbd6743,"Войти",true,()->cardsAction("join",room.id(),0),"",null));
            scrollList(rows,y+154,56);return;
        }
        if(!game.started()){
            button("Добавить бота",x,y+172,w,27,()->cardsAction("bot","",0)).active=minecraft.player!=null&&game.owner().equals(minecraft.player.getUUID().toString())&&game.players().size()<6;
            button("Начать партию",x,y+207,w,29,()->cardsAction("start","",0)).active=minecraft.player!=null&&game.owner().equals(minecraft.player.getUUID().toString())&&game.players().size()>1;
        }else if(!game.over()){
            for(int i=0;i<game.attacks().size();i++){final int n=i;cardHit(x+(i%3)*67,y+94+(i/3)*48,61,46,()->{cardTarget=n;rebuildWidgets();});}
            int pages=Math.max(1,(game.hand().size()+11)/12);handPage=Math.clamp(handPage,0,pages-1);
            for(int i=handPage*12;i<Math.min(game.hand().size(),handPage*12+12);i++){final int card=game.hand().get(i);int n=i%12;cardHit(x+(n%6)*34,top+ph-166+(n/6)*43,30,40,()->cardsAction("play","",card+64*Math.max(0,cardTarget))).active=PhoneDurakGame.canPlay(game,minecraft.player.getUUID().toString(),card,cardTarget);}
            if(pages>1)button((handPage+1)+" / "+pages,x+w-48,y+66,48,14,()->{handPage=(handPage+1)%pages;rebuildWidgets();});
            button("Взять",x,top+ph-75,(w-6)/2,26,()->cardsAction("take","",0)).active=game.players().get(game.defender()).id().equals(minecraft.player.getUUID().toString())&&!game.taking()&&game.covers().contains(-1);
            button("Бито / пас",x+(w+6)/2,top+ph-75,(w-6)/2,26,()->cardsAction("end","",0)).active=game.players().get(game.attacker()).id().equals(minecraft.player.getUUID().toString())&&!game.attacks().isEmpty()&&(game.taking()||!game.covers().contains(-1));
        }
        button("Выйти из стола",x,top+ph-41,w,21,()->{handPage=0;cardsAction("leave","",0);}).transparent();
    }
    private String cardLabel(int card){String[] ranks={"A","2","3","4","5","6","7","8","9","10","J","Q","K"};return ranks[card%13]+new String[]{"♠","♥","♦","♣"}[card/13];}
    private void drawCard(net.minecraft.client.gui.GuiGraphicsExtractor g,int card,int x,int y,int w,int h,boolean selected){
        PhoneButton.rounded(g,x-1,y-1,w+2,h+2,4,selected?theme.accent():0xff47685e);
        PhoneButton.rounded(g,x,y,w,h,3,card==-2?0xff305b8c:card<0?0xff234b3c:0xfff4f0e6);
        if(card>=0)text(g,cardLabel(card),x+3,y+4,PhoneSolitaire.red(card)?0xffba354a:0xff202c37);
        else if(card==-2)text(g,"◆",x+w/2-4,y+8,0xffb6d4ee);
    }
    private void cardsRender(net.minecraft.client.gui.GuiGraphicsExtractor g){
        int x=left+16,y=top+81,w=pw-32;
        if(app.equals("solitaire")){
            if(solitaire==null)return;
            PhoneButton.rounded(g,x-5,y-6,w+10,ph-158,10,0xff163e32);
            drawCard(g,solitaire.stock.isEmpty()?-1:-2,x,y,25,38,false);
            drawCard(g,solitaire.waste.isEmpty()?-1:solitaire.waste.getLast(),x+29,y,25,38,selectedColumn==-1);
            for(int suit=0;suit<4;suit++)drawCard(g,solitaire.foundation[suit]==0?-1:suit*13+solitaire.foundation[suit]-1,x+87+suit*29,y,25,38,false);
            int step=tableauStep();for(int c=0;c<7;c++){var stack=solitaire.columns.get(c);if(stack.isEmpty())drawCard(g,-1,x+c*29,y+55,25,38,false);for(int n=0;n<stack.size();n++)drawCard(g,n<solitaire.hidden[c]?-2:stack.get(n),x+c*29,y+55+n*step,25,38,selectedColumn==c&&n>=selectedIndex);}
            if (solitaire.won()) solitaireWin(g, x, y, w);
            else text(g,navClip("Тяните карту · повторный клик — в дом",w),x,y+42,theme.muted());
            text(g,"Ходов: "+solitaire.moves,x,top+ph-91,theme.muted());return;
        }
        var game=cardsState.game();
        if(game==null){text(g,"Столы игроков на сервере",x,y+133,theme.muted());return;}
        if(!game.started()){int row=0;for(var p:game.players())text(g,p.name()+(p.bot()?" · бот":""),x,y+row++*23,theme.text());return;}
        String me=minecraft.player==null?"":minecraft.player.getUUID().toString();
        for(int i=0;i<game.players().size();i++){
            var p=game.players().get(i);int px=x+(i%2)*(w/2+2),py=y+(i/2)*16;
            String role=i==game.defender()?"Щ":i==game.attacker()?"А":"·";
            String label=(p.id().equals(me)?"Вы":p.name())+" "+role+" · "+(p.out()?"✓":p.cards()+" карт");
            PhoneButton.rounded(g,px,py,w/2-2,14,5,p.id().equals(me)?theme.selected():theme.card());
            text(g,navClip(label,w/2-8),px+3,py+1,theme.text());
        }
        boolean defending=game.players().get(game.defender()).id().equals(me),attacking=game.players().get(game.attacker()).id().equals(me);
        text(g,navClip(game.status(),w),x,y+51,theme.text());
        text(g,"Козырь "+cardLabel(game.trump())+" · Колода "+game.deck(),x,y+66,theme.muted());
        text(g,navClip(defending?(game.hand().stream().anyMatch(c->PhoneDurakGame.canTransfer(game,me,c))?"Можно перевести картой того же ранга":"Защита · выберите светлую карту"):attacking?"Ваш ход · А: атака, Щ: защита":"Подкинуть карту того же ранга",w),x,y+80,theme.accentText());
        for(int i=0;i<game.attacks().size();i++){int cx=x+(i%3)*67,cy=y+94+(i/3)*48;drawCard(g,game.attacks().get(i),cx,cy,27,38,cardTarget==i&&game.covers().get(i)<0);if(game.covers().get(i)>=0)drawCard(g,game.covers().get(i),cx+25,cy+7,27,38,false);}
        if(game.over()){center(g,"Партия завершена",top+ph-132,theme.text());return;}
        for(int i=handPage*12;i<Math.min(game.hand().size(),handPage*12+12);i++){int n=i%12;drawCard(g,game.hand().get(i),x+(n%6)*34,top+ph-166+(n/6)*43,30,40,PhoneDurakGame.canPlay(game,me,game.hand().get(i),cardTarget));}
    }

    private void solitaireWin(GuiGraphicsExtractor g, int x, int y, int width) {
        int center = x + width / 2;
        int baseline = y + 100;
        double time = (System.nanoTime() - solitaireWonAt) / 1_000_000_000.0;
        if (time < 2.65) {
            g.enableScissor(x - 3, y + 40, x + width + 3, top + ph - 83);
            for (int i = 0; i < 45; i++) {
                double age = time - i % 5 * .064;
                if (age <= 0) continue;
                double angle = i * 2.399963;
                double vx = Math.cos(angle) * (37 + i * 13 % 76);
                double vy = -69 - i * 29 % 89;
                int alpha = (int) (232 * Math.clamp((2.65 - time) / .64, 0, 1));
                int color = alpha << 24 | SOLITAIRE_CONFETTI[i % SOLITAIRE_CONFETTI.length] & 0x00ffffff;
                g.pose().pushMatrix();
                g.pose().translate((float) (center + vx * age), (float) (baseline + 16 + vy * age + 79 * age * age));
                g.pose().rotate((float) (angle + age * (2 + i % 4)));
                g.fill(-2,-3,2,i % 3 == 0 ? 1 : 3,color);
                g.pose().popMatrix();
            }
            g.disableScissor();
        }
        int cardWidth = Math.min(167, width - 18);
        PhoneButton.rounded(g, center - cardWidth / 2, baseline, cardWidth, 41, 10, 0xff0f322a);
        PhoneTypography.centered(g, font, "Пасьянс сошёлся!", center, baseline + 13, 13, cardWidth - 14, 0xffffe39b);
    }

    private PhoneNavigationApp railwayApp;
    PhoneNavigationApp.Layout railwayLayout(){return new PhoneNavigationApp.Layout(font,theme,left+16,top+77,pw-32,ph-105);}
    PhoneButton railwayButton(String label,int x,int y,int w,int h,Runnable action){return button(label,x,y,w,h,action);}
    void railwayRows(List<PhoneScrollList.Row> rows,int y,int h){if(scrollPanel!=null)removeWidget(scrollPanel);scrollPanel=addRenderableWidget(new PhoneScrollList(left+16,y,pw-32,Math.max(0,top+ph-32-y),theme,listPositions.computeIfAbsent(app,k->new PhoneScrollList.Position()),rows,h).balanced());}
    void railwayEdit(String value,int x,int y,int w,java.util.function.Consumer<String> change){var edit=new PhoneEditBox(font,x,y,w,20,theme.text(),theme.muted());edit.setHint(PhoneTheme.label("Введите значение…"));edit.setMaxLength(256);edit.setValue(value);edit.setResponder(change);addRenderableWidget(edit);}
    void railwayRedraw(boolean reset){if(reset)listPositions.remove("navigator");rebuildWidgets();}
    void railwayStatus(String value){status(value);}
    void railwayClose(){go("home");}
    public void acceptNavigatorBoard(Object payload){if(railwayApp!=null)railwayApp.board(payload);}
    private PhoneNavigator.Data navigation=new PhoneNavigator.Data(0,0,0,List.of(),List.of(),"");
    private String navFrom="",navTo="",navFilter="";
    private boolean navDestination,navLoading,navSearched;
    private int navSerial,navJourney;
    private long navRequested;
    public void acceptNavigation(PhoneNavigator.Data value){
        if(value.serial()!=navSerial)return;navigation=value;navLoading=false;
        if(app.startsWith("nav"))rebuildWidgets();
    }
    private void navQuery(){navLoading=true;navRequested=System.currentTimeMillis();navSerial++;request("navigator",navFrom,navTo,navSerial);}
    private void navPick(boolean destination){navDestination=destination;navFilter="";go("navstation");}
    private String navClock(long ticks){long minutes=Math.floorMod(ticks+6000,24000)*1440/24000;return String.format(java.util.Locale.ROOT,"%02d:%02d",minutes/60,minutes%60);}
    private String navTime(long ticks){return navClock(navigation.clock()+ticks-navigation.now());}
    private String navDuration(long ticks){long seconds=Math.max(0,ticks/20);return seconds>=60?seconds/60+" мин "+seconds%60+" с":seconds+" с";}
    private String navClip(String value,int width){return font.plainSubstrByWidth(value,width);}
    private void navStations(){
        if(scrollPanel!=null)removeWidget(scrollPanel);
        var rows=new ArrayList<PhoneScrollList.Row>();
        for(String station:navigation.stations())if(station.toLowerCase(java.util.Locale.ROOT).contains(navFilter.toLowerCase(java.util.Locale.ROOT)))
            rows.add(new PhoneScrollList.Row(navClip(station,pw-62),"Железнодорожная станция","",0,"",true,()->{if(navDestination)navTo=station;else navFrom=station;navSearched=false;go("navigator");},"",null));
        scrollList(rows,top+136,57);
    }
    private void navigationWidgets(){
        int x=left+16,y=top+77,w=pw-32;
        if(app.equals("navstation")){
            var field=new PhoneEditBox(font,x+12,y+21,w-24,22,theme.text(),theme.muted());field.setHint(PhoneTheme.label("Поиск станции…"));field.setValue(navFilter);addRenderableWidget(field);
            field.setResponder(value->{navFilter=value;listPositions.remove(app);navStations();});navStations();return;
        }
        var rows=new ArrayList<PhoneScrollList.Row>();
        if(app.equals("navroute")){
            if(navJourney<navigation.journeys().size()){
                var journey=navigation.journeys().get(navJourney);
                for(var leg:journey.legs()){
                    rows.add(new PhoneScrollList.Row(navClip(leg.train(),w-24),leg.line().isBlank()?"Поезд":navClip("Линия · "+leg.line(),w-24),"",0,"",false,()->{},"",null));
                    rows.add(new PhoneScrollList.Row(navClip(leg.from(),w-24),navTime(leg.departure())+" · Посадка"+(leg.estimated()?" · ≈":""),"",0,"",false,()->{},"",null));
                    rows.add(new PhoneScrollList.Row(navClip(leg.to(),w-24),navTime(leg.arrival())+" · Прибытие","",0,"",false,()->{},"",null));
                }
            }
            scrollList(rows,y+32,56);return;
        }
        button("Откуда · "+navClip(navFrom.isEmpty()?"Выберите станцию":navFrom,w-70),x,y+22,w,38,()->navPick(false)).row(theme.text(),theme.muted());
        button("Куда · "+navClip(navTo.isEmpty()?"Выберите станцию":navTo,w-60),x,y+68,w,38,()->navPick(true)).row(theme.text(),theme.muted());
        button("Поменять местами",x,y+113,w,24,()->{String old=navFrom;navFrom=navTo;navTo=old;navSearched=false;rebuildWidgets();}).transparent();
        button(navLoading?"Поиск…":"Найти маршрут",x,y+145,w,30,()->{navSearched=true;navQuery();rebuildWidgets();}).active=!navLoading&&!navFrom.isEmpty()&&!navTo.isEmpty()&&!navFrom.equals(navTo);
        if(navSearched&&!navLoading&&navigation.error().isEmpty())for(int i=0;i<navigation.journeys().size();i++){
            final int index=i;var j=navigation.journeys().get(i);
            String trains=j.legs().stream().map(PhoneNavigator.Leg::train).distinct().collect(java.util.stream.Collectors.joining(" → "));
            rows.add(new PhoneScrollList.Row(navTime(j.departure())+" — "+navTime(j.arrival())+" · "+Math.max(0,j.legs().size()-1)+" перес.",navClip(trains,w-24),"",0,"",true,()->{navJourney=index;go("navroute");},"",null));
        }
        scrollList(rows,y+203,64);
    }
    private void navigationRender(GuiGraphicsExtractor g,int fg,int muted){
        int x=left+16,y=top+77,w=pw-32;
        if(app.equals("navstation")){text(g,navDestination?"Станция назначения":"Станция отправления",x,y-2,muted);PhoneButton.rounded(g,x,y+13,w,35,12,theme.card());if(navigation.stations().isEmpty())text(g,"Нет доступных станций",x,y+66,muted);return;}
        if(app.equals("navroute")){
            if(navJourney<navigation.journeys().size()){var j=navigation.journeys().get(navJourney);text(g,navDuration(j.arrival()-j.departure())+" в пути · "+j.legs().size()+" поезд(а)",x,y,muted);}return;
        }
        text(g,"Железнодорожные маршруты",x,y-1,muted);
        text(g,navLoading?"Получаем расписание…":!navigation.error().isEmpty()?"Расписание недоступно":navigation.stations().size()+" станций · Railways Navigator",x,y+187,muted);
        if(!navigation.error().isEmpty()){
            int yy=y+215;for(var line:font.split(PhoneTheme.label(navigation.error()),w)){PhoneTypography.draw(g,font,line,x,yy,muted);yy+=14;}
        }else if(navSearched&&!navLoading&&navigation.journeys().isEmpty())text(g,"Маршрутов не найдено",x,y+218,muted);
        else if(!navSearched&&!navLoading)text(g,"Выберите станции для поиска",x,y+218,muted);
    }
    private String lootModel="";private String lootReward="";private long lootAt;private boolean lootPending;
    private static boolean usesRoundedHandset(String d){return PhoneStyle.ios(d);}
    private String deviceName(){if(laptop)return computer.label();return Catalog.MODELS.stream().filter(m->m.id().equals(theme.device)).map(Catalog.Model::label).findFirst().orElse("Телефон");}
    private boolean mi9t() { return !laptop && PhoneHandset.MI_9T.equals(PhoneClient.device()); }
    private String systemName(){if(mi9t())return PhoneClient.miFirmware().label;return switch(theme.device){case PhoneHandset.MELON, PhoneHandset.NOTHING->"TurboMobile OS";case "handset_007"->"HyperOS";case "handset_006"->"OxygenOS";case "handset_003"->"Pixel UI";case "handset_013","handset_008","handset_005","handset_004","handset_001"->"iOS";case "handset_011"->"ColorOS";case "handset_012"->"MagicOS";default->"One UI";};}
    private String marketName(){return usesRoundedHandset(theme.device)?"App Store":"Play Маркет";}
    private String appTitle(String id){
        if (id.equals(PhoneAccessoryEditor.APP)) return PhoneAccessoryEditor.TITLE;
        if(id.equals(PocketPet.APP))return PocketPet.TITLE;if(BoardGameRelay.APPS.contains(id))return BoardGameRelay.title(id);if(id.equals("camera"))return "Камера";if(id.equals(FoxMobileApp.ID))return "Fox Mobile";if(laptop&&id.equals("settings"))return "Параметры";if(laptop&&id.equals("browser"))return "Браузер";if(laptop&&id.equals("market"))return "Приложения";if(id.equals("four"))return "4 в ряд";if(id.equals("solitaire"))return "Косынка";if(id.equals("durak"))return "Дурак";if(id.equals("music"))return "Музыка";if(id.equals("browser"))return switch(PhoneAppIcons.pack(theme.device)){case "ios"->"Safari";case "oneui"->"Samsung Internet";default->"Браузер";};if(id.equals("neftgames"))return "NeftGames";if(id.equals("youtube"))return "YouTube";if(id.equals("tiktok"))return "TikTok";if(id.equals("twitch"))return "Twitch";if(id.equals("kick"))return "Kick";if(id.equals("doom"))return "DOOM";if(id.equals("market"))return marketName();int game=Arrays.asList(PhoneGame.IDS).indexOf(appIcon(id));return game>=0?PhoneGame.TITLES[game]:CORE_TITLES[CORE_IDS.indexOf(id)];
    }
    private int appColor(String id){
        if (id.equals(PhoneAccessoryEditor.APP)) return 0xff5d4cb1;
        if(id.equals(PocketPet.APP))return 0xff297860;if(BoardGameRelay.APPS.contains(id))return id.equals(BoardGameRelay.BATTLESHIP)?0xff25698a:0xff514987;if(id.equals("camera"))return 0xff52647c;if(id.equals(FoxMobileApp.ID))return 0xffec8237;if(id.equals("four"))return 0xff2b5794;if(id.equals("solitaire"))return 0xff268867;if(id.equals("durak"))return 0xffbd6743;if(id.equals("music"))return 0xff409eae;if(id.equals("browser"))return 0xff4285f4;if(id.equals("neftgames"))return 0xffeab63a;if(id.equals("youtube"))return 0xffff0033;if(id.equals("tiktok"))return 0xff15151b;if(id.equals("twitch"))return 0xff7339ce;if(id.equals("kick"))return 0xff1e6b35;if(id.equals("doom"))return 0xffa8492e;int game=Arrays.asList(PhoneGame.IDS).indexOf(appIcon(id));return game>=0?GAME_COLORS[game]:CORE_COLORS[CORE_IDS.indexOf(id)];
    }
    private String installKey(String id){return id.startsWith("game_")?id.substring(5):id;}
    private int boomboxPrice(){return data.offers().stream().filter(o->o.id().equals("boombox")).mapToInt(PhoneData.Offer::price).findFirst().orElse(1500);}
    private int lootPrice(String kind){return data.offers().stream().filter(o->o.id().equals(kind+"_lootbox")).mapToInt(PhoneData.Offer::price).findFirst().orElse(kind.equals("phone")?2500:250);}
    private void buyLoot(String kind){if(lootPending)return;lootPending=true;request("lootbox",kind,"",0);}
    private boolean distributionApp(String id){return !Distribution.CURSEFORGE||(!webApp(id)&&!id.equals("doom"));}
    private void launchApp(String id) {
        launchApp(id, theme.appSlots.getOrDefault(id, -1));
    }

    private void launchApp(String id, int slot) {
        String previousIcon = launchingIcon;
        int previousSlot = launchingSlot;
        launchingIcon = id;
        launchingSlot = slot;
        try {
            if (activateApp(id) && supportsRecentDock() && homeApps().contains(id)) {
                theme.rememberApp(id);
                if (fromHand && id.equals(FoxMobileApp.ID)) PhoneHandMode.refreshLauncher();
            }
        } finally {
            launchingIcon = previousIcon;
            launchingSlot = previousSlot;
        }
    }

    private boolean activateApp(String id){
        if(!distributionApp(id)){status("Недоступно в сборке CurseForge");return false;}
        if(id.equals("camera")){openWorldPhoto("");return worldPhoto != null;}
        if (id.equals(PhoneAccessoryEditor.APP)) {
            PhoneAccessoryEditor.open(this);
            return true;
        }
        if(id.equals(FoxMobileApp.ID)){
            if(!FoxMobileApp.installed())status("В этой сборке нет Fox Mobile");
            else if(!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("voicechat"))status("Установи Simple Voice Chat для Fox Mobile");
            else if(PhoneHandInput.openFox(minecraft, handDisplay))return true;
            else status("Не удалось открыть Fox Mobile");
            return false;
        }
        if(DOWNLOADS.contains(id)&&!theme.installed.contains(installKey(id))){go("market");status("Установите «"+appTitle(id)+"»");return false;}
        if(id.equals("solitaire")){if(solitaire==null)solitaire=new PhoneSolitaire();go(id);return true;}
        if(id.equals("four")){fourShowContacts=false;go(id);return true;}
        if(BoardGameRelay.APPS.contains(id)){acceptTableGames();go(id);return true;}
        if(id.equals(PocketPet.APP)){pocketPet();go(id);return true;}
        if(id.equals("durak")){go(id);cardsAction("list","",0);return true;}
        if(webApp(id)){if(browser!=null)browser.detach();browser=PhoneBrowser.acquire(id,handDisplay);webFocus=!handDisplay;webMenu=false;go(id);return true;}
        if(id.equals("doom")){if(doom!=null)doom.close();doom=new PhoneDoom();doom.sensitivity(theme.doomSensitivity);doom.volume(theme.doomVolume);go("doom");return true;}
        if(id.equals("game_courier")){acceptTableGames();go(BoardGameRelay.COURIER_RACE);return true;}
        if(id.startsWith("game_")){launchGame(Arrays.asList(PhoneGame.IDS).indexOf(id.substring(5)));return true;}
        if(id.equals("navigator")){if(railwayApp==null)railwayApp=PhoneNavigationApp.create(this);go(id);if(railwayApp!=null)railwayApp.open();else navQuery();rebuildWidgets();}else go(id);
        return true;
    }
    private PhoneLauncherGrid launcherGrid() {
        boolean unfolded = handsetUnfolded || !handDisplay && foldable == PhoneFold.DUO && pw == foldable.openWidth;
        int columns = laptop ? 4 : PhoneLauncherGrid.columns(theme.device, unfolded);
        return new PhoneLauncherGrid(theme.device, left, top, pw, ph, columns);
    }

    private record WidgetPosition(int group, int row) {
        static WidgetPosition of(PhoneTheme.HomeWidget widget) {
            return new WidgetPosition(widget.page * 2 + Math.round(widget.x), Math.round(widget.y * 2));
        }

        boolean covers(int slot) {
            return !PhoneHomeLayout.dock(slot) && PhoneLauncherGrid.group(slot) == group
                    && PhoneLauncherGrid.row(slot) >= row && PhoneLauncherGrid.row(slot) < row + 2;
        }

        void place(PhoneTheme.HomeWidget widget) {
            widget.page = group / 2;
            widget.x = group % 2;
            widget.y = row / 2f;
        }
    }

    private PhoneTheme.HomeWidget homeWidget(String id) {
        if (!id.startsWith("@")) return null;
        for (var widget : theme.homeWidgets) if (id.equals("@" + widget.id)) return widget;
        return null;
    }

    private int launcherLastGroup() {
        int last = 0;
        for (int slot : theme.appSlots.values()) {
            if (!PhoneHomeLayout.dock(slot)) last = Math.max(last, PhoneLauncherGrid.group(slot));
        }
        for (var widget : theme.homeWidgets) last = Math.max(last, WidgetPosition.of(widget).group());
        return Math.min(PhoneLauncherGrid.MAX_GROUPS - 1, last);
    }

    private int launcherPages() { return launcherLastGroup() / 2 + 1; }

    private String widgetAt(double x, double y) {
        var grid = launcherGrid();
        int view = grid.view(homeGroup);
        for (int i = theme.homeWidgets.size() - 1; i >= 0; i--) {
            var widget = theme.homeWidgets.get(i);
            var position = WidgetPosition.of(widget);
            int wx = grid.widgetX(position.group()), wy = grid.widgetY(position.row());
            if (grid.view(position.group()) == view
                    && x >= wx && x < wx + grid.widgetWidth() && y >= wy && y < wy + grid.widgetHeight()) {
                return "@" + widget.id;
            }
        }
        return "";
    }

    private static boolean widgetFits(PhoneTheme.HomeWidget moving, WidgetPosition target,
                                      List<PhoneTheme.HomeWidget> widgets) {
        for (var widget : widgets) {
            if (widget == moving) continue;
            var position = WidgetPosition.of(widget);
            if (position.group() == target.group() && Math.abs(position.row() - target.row()) < 2) return false;
        }
        return true;
    }

    private static WidgetPosition firstFreeWidgetPosition(PhoneTheme.HomeWidget moving,
                                                         List<PhoneTheme.HomeWidget> widgets, int reservedSlot) {
        for (int page = 0; page < PhoneLauncherGrid.MAX_GROUPS / 2; page++) {
            for (int row = 0; row < 3; row++) {
                for (int column = 0; column < 2; column++) {
                    var position = new WidgetPosition(page * 2 + column, row);
                    if ((reservedSlot < 0 || !position.covers(reservedSlot)) && widgetFits(moving, position, widgets)) {
                        return position;
                    }
                }
            }
        }
        return null;
    }

    private void migrateWidgetGrid() {
        if (theme.widgetGridRevision >= 2) return;
        var placed = new ArrayList<PhoneTheme.HomeWidget>();
        for (var widget : theme.homeWidgets) {
            var position = WidgetPosition.of(widget);
            if (!widgetFits(widget, position, placed)) position = firstFreeWidgetPosition(widget, placed, -1);
            if (position != null) position.place(widget);
            placed.add(widget);
        }
        theme.widgetGridRevision = 2;
        theme.save();
    }

    private void addHomeWidget(String kind) {
        if (theme.homeWidgets.size() >= 16) {
            status("Не больше 16 виджетов");
            return;
        }
        var widget = new PhoneTheme.HomeWidget(kind, 0, 0, 0);
        var position = firstFreeWidgetPosition(widget, theme.homeWidgets, -1);
        if (position == null) {
            status("Нет свободного места");
            return;
        }
        position.place(widget);
        theme.homeWidgets.add(widget);
        theme.homePages = launcherPages();
        homeGroup = position.group();
        theme.save();
        go("home");
    }

    private boolean widgetBlocksSlot(int slot) {
        for (var widget : theme.homeWidgets) if (WidgetPosition.of(widget).covers(slot)) return true;
        return false;
    }

    private void makeRoomForApp(int slot) {
        for (var widget : theme.homeWidgets) {
            if (!WidgetPosition.of(widget).covers(slot)) continue;
            var position = firstFreeWidgetPosition(widget, theme.homeWidgets, slot);
            if (position != null) position.place(widget);
        }
    }

    private void avoidWidgetIcons() {
        for (var entry : theme.appSlots.entrySet()) {
            if (!widgetBlocksSlot(entry.getValue())) continue;
            for (int slot = 0; slot < PhoneLauncherGrid.MAX_GROUPS / 2 * 20; slot++) {
                if (slot % 20 >= 16 || theme.appSlots.containsValue(slot) || widgetBlocksSlot(slot)) continue;
                entry.setValue(slot);
                break;
            }
        }
    }

    private void renderWidgetPage(GuiGraphicsExtractor g, PhoneLauncherGrid grid, int view, float shift) {
        g.pose().pushMatrix();
        g.pose().translate(shift, 0);
        for (var widget : theme.homeWidgets) {
            var position = WidgetPosition.of(widget);
            if (grid.view(position.group()) != view || draggedHome.equals("@" + widget.id)) continue;
            PhoneStyle.widget(g, font, theme, widget.kind, grid.widgetX(position.group()),
                    grid.widgetY(position.row()), grid.widgetWidth(), grid.widgetHeight());
        }
        g.pose().popMatrix();
    }

    private int homeCell(double x, double y) {
        var grid = launcherGrid();
        return grid.slotAt(grid.view(homeGroup), x, y);
    }

    private WidgetPosition widgetDrop(PhoneLauncherGrid grid, double x, double y) {
        return new WidgetPosition(grid.widgetGroupAt(grid.view(homeGroup), x), grid.widgetRowAt(y));
    }

    private int neighborHome(PhoneLauncherGrid grid, float shift) {
        return homeGesture ? grid.view(homeGroup) + (shift < 0 ? 1 : -1) : previousHome;
    }

    private void turnHome(int delta) {
        var grid = launcherGrid();
        int view = grid.view(homeGroup), lastView = grid.view(launcherLastGroup());
        if (!draggedHome.isEmpty()) lastView = Math.min(lastView + 1, grid.view(PhoneLauncherGrid.MAX_GROUPS - 1));
        int target = Math.clamp(view + delta, 0, lastView);
        float shift = pageShift();
        pageAt = System.currentTimeMillis();
        if (target == view) {
            pageFrom = shift;
            previousHome = -1;
            return;
        }
        previousHome = view;
        pageFrom = (target > view ? pw : -pw) + shift;
        homeGroup = grid.firstGroup(target);
        homeEdgeAt = pageAt;
        rebuildWidgets();
    }

    private String installing="";
    private boolean controlHint;
    private boolean blockDragging;private double blockX,blockY;
    private static final int[] GAME_COLORS={0xff6d7cf6,0xffb16aee,0xff39b98b,0xffec9c42,0xffd5a548,0xff658fc8,0xff4caa82,0xff33678d,0xff167780,0xff624180};
    private boolean gameOpen(){return app.startsWith("game_")&&game!=null;}
    private final PhoneArcadeInput arcadeInput = new PhoneArcadeInput();
    private PhoneButton arcadeKeyboard;
    private int gameCellX, gameCellY;
    private boolean orbOrbit, gameFlagTool;
    private PhoneArcadeRace race;
    private String raceMatchId = "";
    private int raceScore = -1;

    private void launchGame(int i){
        if (i < 0 || i >= PhoneGame.IDS.length) return;
        arcadeInput.cancel();
        orbOrbit = false;
        gameFlagTool = false;
        gameCellX = gameCellY = 0;
        race=null;
        game=new PhoneGame(PhoneGame.Kind.values()[i]);
        go("game_"+PhoneGame.IDS[i]);
    }

    private void launchRace(TableGame table) {
        var match = table.match();
        arcadeInput.cancel();
        race = new PhoneArcadeRace(match.seed());
        raceMatchId = match.id();
        raceScore = -1;
        game = race.player();
        go("game_" + PhoneGame.IDS[game.kind.ordinal()]);
    }

    private void arcadeEnd() {
        if (race != null && raceScore < 0 && game.over) {
            raceScore = game.score;
            var table = tableGame(BoardGameRelay.COURIER_RACE);
            if (table.match() != null && table.match().id().equals(raceMatchId)) tableSend(table, "finish", "", raceScore);
        }
    }

    private void restartGame() {
        if (race != null) {
            go(BoardGameRelay.COURIER_RACE);
        } else {
            launchGame(Arrays.asList(PhoneGame.IDS).indexOf(app.substring(5)));
        }
    }

    private void handGameKey(KeyEvent event, int key) {
        int dx = (key == 262 ? 1 : 0) - (key == 263 ? 1 : 0);
        int dy = (key == 264 ? 1 : 0) - (key == 265 ? 1 : 0);
        if (game.kind == PhoneGame.Kind.MINES || game.kind == PhoneGame.Kind.BLOCK) {
            boolean block = game.kind == PhoneGame.Kind.BLOCK;
            gameCellX = Math.clamp(gameCellX + dx, 0, game.width - 1);
            gameCellY = Math.clamp(gameCellY + dy, 0, game.height - 1);
            if (event.isConfirmation()) {
                game.click(gameCellX, gameCellY, !block && gameFlagTool);
                if (block && game.tray[game.selected] == null) selectGamePiece(1);
            }
        } else if (orbOrbit && game.orbBurst != null) {
            if (dx != 0 || dy != 0) game.orbBurst.orbit(dx * .085, dy * .055);
        } else if (event.isConfirmation() && (game.kind == PhoneGame.Kind.DINO || game.kind == PhoneGame.Kind.TETRIS)) {
            game.key(32);
        } else game.key(key);
    }

    private String arcadeControls() {
        if (handDisplay) return switch (game.kind) {
            case TETRIS -> "← → · сдвиг. ↑ · поворот. ↓ · вниз. Enter · сброс.";
            case SNAKE -> "Стрелки · направление.";
            case MERGE -> "Стрелки · сдвиг плиток.";
            case DINO -> "↑ или Enter · прыжок. ↓ · присесть.";
            case BIRD -> "↑ или Enter · взмах.";
            case COURIER -> "Enter · старт. ← → · полоса. ↑ · прыжок. ↓ · подкат.";
            case MINES, SUDOKU, ORB_BURST, BLOCK -> "Стрелки · выбор. Enter · действие.";
        };
        return switch (game.kind) {
            case TETRIS -> "← → / A D: движение · ↑ / W: поворот · ↓ / S: вниз · пробел: сброс · P: пауза";
            case SNAKE -> "Стрелки или WASD: направление · P: пауза";
            case DINO -> "Пробел / ↑ / W / ЛКМ: прыжок · отпусти раньше: короткий прыжок · ↓ / S: присесть · P: пауза";
            case BIRD -> "Пробел, ↑ или ЛКМ: взмах · P: пауза";
            case COURIER -> "Коснись трассы для старта. Свайп вбок — полоса, вверх — прыжок, вниз — подкат.";
            case MERGE, MINES, SUDOKU, ORB_BURST, BLOCK -> "Касание · выбор.";
        };
    }

    private void selectGamePiece(int direction) {
        for (int step = 1; step < game.tray.length; step++) {
            int slot = Math.floorMod(game.selected + direction * step, game.tray.length);
            if (game.tray[slot] == null) continue;
            game.selected = slot;
            return;
        }
    }

    private void drawHandGameCell(GuiGraphicsExtractor graphics, int gameLeft) {
        if (!handDisplay || game.over || game.paused) return;
        if (game.kind != PhoneGame.Kind.MINES && game.kind != PhoneGame.Kind.BLOCK) return;
        int cell = PhoneGamesView.cell(game);
        int x = PhoneGamesView.bx(game, gameLeft) + gameCellX * cell, y = PhoneGamesView.by(top) + gameCellY * cell;
        if (game.kind == PhoneGame.Kind.BLOCK) {
            var piece = game.tray[game.selected];
            if (piece == null) return;
            int color = game.fits(piece, gameCellX, gameCellY) ? 0x997ef0ba : 0x99ff8888;
            for (int row = 0; row < Math.min(piece.length, game.height - gameCellY); row++) {
                for (int column = 0; column < Math.min(piece[row].length, game.width - gameCellX); column++) {
                    if (piece[row][column] != 0) PhoneButton.rounded(graphics, x + column * cell + 2,
                            y + row * cell + 2, cell - 4, cell - 4, 3, color);
                }
            }
            PhoneButton.focusRing(graphics, gameLeft + 17 + game.selected * 68, top + 336, 50, 42, 0xffd5e5ff);
            center(graphics, "Enter · поставить фигуру", top + 379, theme.muted());
        } else center(graphics, gameFlagTool ? "Enter · поставить или снять флаг" : "Enter · открыть клетку",
                top + 367, theme.muted());
        PhoneButton.focusRing(graphics, x + 1, y + 1, cell - 2, cell - 2, 0xffd5e5ff);
    }
    private String subscriptionTerm(){int m=Math.max(1,data.elytraMinutes());return m%60==0?m/60+" ч":m+" мин";}
    private java.util.List<String> homeApps(){
        var result=new ArrayList<>(List.of("phone","max","contacts","gallery","settings","market"));
        if(laptop)result.add(5,"shop");
        result.add(FoxMobileApp.ID);
        result.add("camera");
        result.add("clock");
        result.add("ideas");
        if (!laptop) result.add(PhoneAccessoryEditor.APP);
        for(String id:DOWNLOADS)if(distributionApp(id)&&theme.installed.contains(installKey(id)))result.add(id);
        return result;
    }

    private boolean supportsRecentDock() {
        return !laptop && PhoneLauncherGrid.columns(theme.device, true) > 4;
    }

    private void refreshRecentDock(List<String> apps) {
        if (!supportsRecentDock()) return;
        var candidates = new ArrayList<>(apps);
        candidates.removeIf(id -> PhoneHomeLayout.dock(theme.appSlots.getOrDefault(id, -1)));
        if (!FoxMobileApp.installed() || !net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("voicechat")) {
            candidates.remove(FoxMobileApp.ID);
        }
        var shortcuts = new LinkedHashSet<>(theme.recentApps);
        shortcuts.retainAll(candidates);
        // Keep the random suggestions stable across reopens and launcher rebuilds.
        Collections.shuffle(candidates, new Random(theme.profileSeed()));
        shortcuts.addAll(candidates);
        recentDock = shortcuts.stream().limit(PhoneLauncherGrid.RECENT_COUNT).toList();
    }

    List<PhoneHandMode.App> handLauncher() {
        theme.device = mi9t() ? PhoneClient.miFirmware().style : PhoneClient.device();
        configureHomeLayout();
        var entries = new ArrayList<PhoneHandMode.App>();
        for (String id : homeApps()) entries.add(new PhoneHandMode.App(id, theme.appSlots.get(id)));
        for (int i = 0; i < recentDock.size(); i++) {
            entries.add(new PhoneHandMode.App(recentDock.get(i), PhoneLauncherGrid.recentSlot(i)));
        }
        return List.copyOf(entries);
    }

    int handLastGroup() { return launcherLastGroup(); }
    String handPin() { return theme.pinHash; }

    void resetHandPageAnimation() {
        previousHome = -1;
        pageFrom = 0;
    }

    void animateHandPage(int previousView, int direction) {
        float shift = pageShift();
        previousHome = previousView;
        pageFrom = Math.clamp(direction * pw + shift, -pw, pw);
        pageAt = System.currentTimeMillis();
    }

    boolean handPageAnimating() { return Math.abs(pageShift()) > .1f; }

    void extractHandLauncher(GuiGraphicsExtractor g, int width, int height) {
        pw = width;
        ph = height;
        applyPhoneStyle();
        g.fill(0,0,pw,ph,theme.bg());
        wallpaper(g);
        PhoneStyle.clock(g,font,theme.device,LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),17,12,1f,0xffffffff);
        PhoneIcons.battery(g,pw-49,10,(int)Math.clamp(data.phoneEnergy(),0,100),0xffffffff);
        if (PhoneHandMode.locked()) {
            lockRender(g);
            return;
        }
        var grid = new PhoneLauncherGrid(theme.device, 0, 0, width, height, PhoneHandMode.columns());
        int view = grid.view(PhoneHandMode.group());
        PhoneStyle.homeChrome(g, font, theme, grid);
        float shift = pageShift();
        g.enableScissor(0, 34, width, grid.dotsY() - 4);
        if (Math.abs(shift) > .1f && previousHome >= 0) {
            float previousShift = shift - Math.copySign(width, shift);
            renderWidgetPage(g, grid, previousHome, previousShift);
            renderHomePage(g, grid, previousHome, previousShift, -1);
        }
        renderWidgetPage(g, grid, view, shift);
        renderHomePage(g, grid, view, shift, -1);
        g.disableScissor();
        drawHomeDock(g, grid, -1);
        var apps = PhoneHandMode.apps();
        if (!apps.isEmpty()) {
            int slot = apps.get(PhoneHandMode.focus()).slot(), size = grid.tileSize(slot);
            boolean dock = PhoneLauncherGrid.dock(slot);
            if (!dock) g.enableScissor(0, 34, width, grid.dotsY() - 4);
            PhoneButton.focusRing(g, grid.tileX(slot) - 2 + (dock ? 0 : Math.round(shift)),
                    grid.cellY(slot) - 2, size + 4, size + 4, 0xffd5e5ff);
            if (!dock) g.disableScissor();
        }
        drawHomeDots(g, grid, view);
    }

    private void configureHomeLayout() {
        theme.ensureWidgets();
        migrateWidgetGrid();
        var apps = homeApps();
        if (theme.layoutRevision < 3) {
            theme.appSlots.clear();
            int[] slots = laptop ? new int[]{16, 17, 18, 19, 12, 13, 14}
                    : melonPhone() ? new int[]{16, 17, 18, 19, 8, 9, 10, 11, 28, 29}
                    : new int[]{16, 17, 18, 19, 12, 14};
            for (int i = 0; i < slots.length; i++) theme.appSlots.put(apps.get(i), slots[i]);
            theme.homePages = 1;
            theme.layoutRevision = 4;
            theme.save();
        }
        if (theme.layoutRevision < 4) {
            theme.appSlots.replaceAll((id, slot) -> PhoneHomeLayout.migrateSlot(slot));
            theme.layoutRevision = 4;
            theme.save();
        }
        var previous = new LinkedHashMap<>(theme.appSlots);
        boolean newFox = !theme.appSlots.containsKey(FoxMobileApp.ID);
        PhoneHomeLayout.ensure(theme.appSlots, apps);
        avoidWidgetIcons();
        if (newFox && theme.appSlots.get(FoxMobileApp.ID) >= 20) {
            for (int slot = 0; slot < 16; slot++) {
                if (widgetBlocksSlot(slot)) continue;
                PhoneHomeLayout.move(theme.appSlots, FoxMobileApp.ID, slot);
                break;
            }
        }
        if (draggedHome.isEmpty()) {
            theme.homePages = launcherPages();
            homeGroup = Math.min(homeGroup, launcherLastGroup());
        }
        if (!previous.equals(theme.appSlots)) theme.save();
        refreshRecentDock(apps);
    }

    private void homeWidgets() {
        if (homeMenu && handDisplay) {
            button("Добавить виджет",homeMenuX+4,homeMenuY+4,156,34,()->homeMenuAction(false)).hitOnly();
            button("Изменить обои",homeMenuX+4,homeMenuY+38,156,34,()->homeMenuAction(true)).hitOnly();
            return;
        }
        configureHomeLayout();
        var grid = launcherGrid();
        int view = grid.view(homeGroup);
        for (String id : homeApps()) {
            int slot = theme.appSlots.get(id);
            if (id.equals(draggedHome) || !grid.visible(slot, view)) continue;
            Runnable launch = () -> launchHomeIcon(id, slot);
            if (PhoneHomeLayout.dock(slot)) {
                if (handDisplay) {
                    int size = grid.tileSize(slot);
                    button(appTitle(id), grid.tileX(slot), grid.cellY(slot), size, size, launch).hitOnly();
                }
            } else {
                button(appTitle(id), grid.cellX(slot), grid.cellY(slot), grid.cell(), grid.buttonHeight(), launch)
                        .icon(appIcon(id), appColor(id));
            }
        }
        if (grid.hasRecentDock()) {
            for (int i = 0; i < recentDock.size(); i++) {
                String id = recentDock.get(i);
                int slot = PhoneLauncherGrid.recentSlot(i), size = grid.tileSize(slot);
                button(appTitle(id), grid.tileX(slot), grid.cellY(slot), size, size,
                        () -> launchHomeIcon(id, slot)).hitOnly();
            }
        }
    }

    private void launchHomeIcon(String id, int slot) {
        if (!PhoneLauncherGrid.dock(slot)) homeGroup = PhoneLauncherGrid.group(slot);
        launchApp(id, slot);
    }

    private void homeMenuAction(boolean wallpaper) {
        homeMenu = false;
        if (wallpaper) wallpaperFromHome = true;
        go(wallpaper ? "wallpapers" : "widgets");
    }

    private void openHomeMenu(double x, double y) {
        homeGesture = false;
        pressedHome = draggedHome = "";
        pageFrom = 0;
        previousHome = -1;
        homeMenuX = (int)Math.clamp(x,left+12,left+pw-176);
        homeMenuY = (int)Math.clamp(y,top+38,top+ph-100);
        homeMenu = true;
        if (handDisplay) rebuildWidgets();
    }

    private void closeHomeMenu() {
        homeMenu = false;
        if (handDisplay) rebuildWidgets();
    }

    private PocketPet pocketPet() {
        if (theme.pocketPet == null) {
            theme.pocketPet = new PocketPet(System.currentTimeMillis());
            theme.save();
        }
        return theme.pocketPet;
    }

    private void petCare(PocketPet.Care care) {
        long now = System.currentTimeMillis();
        var pet = pocketPet();
        var needs = pet.needs(now);
        if (care == PocketPet.Care.PLAY && (needs.food() < 12 || needs.energy() < 15)) {
            status("Покормите питомца или дайте ему отдохнуть");
        } else if (pet.care(care, now)) {
            theme.save();
        } else {
            status("Подождите немного или выберите другое действие");
        }
    }

    private void petWidgets(int x, int w) {
        var toy = petLayout(x, top + 77, w, false);
        petKey(toy, 0, "Кормить", PocketPet.Care.FEED);
        petKey(toy, 1, "Играть", PocketPet.Care.PLAY);
        petKey(toy, 2, "Отдых", PocketPet.Care.REST);
    }

    private void petKey(PhoneTamagotchiView.Layout toy, int index, String title, PocketPet.Care care) {
        int w = toy.keyWidth(), h = toy.keyHeight();
        button(title, toy.keyX(index) - w / 2, toy.keyY() - h / 2, w, h, () -> petCare(care)).hitOnly();
    }

    private PhoneTamagotchiView.Layout petLayout(int x, int y, int w, boolean shared) {
        int footer = shared ? 91 : 58;
        return PhoneTamagotchiView.layout(x, y, w, top + ph - y - footer);
    }

    private void petRender(GuiGraphicsExtractor g, int x, int y, int w) {
        petRender(g, x, y, w, pocketPet().needs(System.currentTimeMillis()), false);
    }

    private void petRender(GuiGraphicsExtractor g, int x, int y, int w, PocketPet.Needs needs, boolean shared) {
        var toy = petLayout(x, y, w, shared);
        PhoneTamagotchiView.draw(g, toy, needs, shared, System.currentTimeMillis());
        int row = toy.atY(250), space = (w - 8) / 3;
        petMeter(g, "Сытость", needs.food(), x, row, space, 0xffeda36c);
        petMeter(g, "Настроение", needs.mood(), x + space + 4, row, space, 0xffcf8fe8);
        petMeter(g, "Энергия", needs.energy(), x + space * 2 + 8, row, space, 0xff72cfb6);
    }

    private void petMeter(GuiGraphicsExtractor g, String title, int value, int x, int y, int w, int color) {
        PhoneTypography.centered(g, font, title, x + w / 2, y, 10, w, theme.muted());
        PhoneButton.rounded(g, x, y + 13, w, 7, 4, theme.surface());
        PhoneButton.rounded(g, x, y + 13, w * value / 100, 7, 4, color);
        PhoneTypography.centered(g, font, value + "%", x + w / 2, y + 23, 10, w, theme.text());
    }

    private static final class TableGame {
        final String id;
        BoardGameRelay.View view;
        TicTacToe tic;
        Battleship sea;
        Battleship.Setup fleetDraft;
        String fleetMatch = "";
        boolean fleetVertical;
        PhoneChess chess;
        PhoneColorCards cards;
        int selected = -1, promotion = -1, cardPage;
        boolean chooseColor;
        boolean chooseFriend;
        String ignored = "", noticed = "";

        TableGame(String id) { this.id = id; view = BoardGameRelay.view(id); }

        BoardGameRelay.Match match() {
            var match = view.match();
            return match != null && !match.id().equals(ignored) ? match : null;
        }

        boolean offline() { return tic != null || sea != null || chess != null || cards != null; }
        boolean finished() {
            if (chess != null) return chess.finished();
            if (cards != null) return cards.finished();
            return sea != null ? sea.finished() : tic.finished();
        }
        boolean isSea() { return id.equals(BoardGameRelay.BATTLESHIP); }
        boolean isChess() { return id.equals(BoardGameRelay.CHESS); }
        boolean isCards() { return id.equals(BoardGameRelay.COLOR_CARDS); }
        boolean isRace() { return id.equals(BoardGameRelay.COURIER_RACE); }
        boolean isPetRoom() { return id.equals(BoardGameRelay.PET_ROOM); }
        int side() { return isChess() ? 8 : isSea() ? Battleship.SIDE : 3; }
        String move() { return isSea() ? "fire" : "play"; }

        void startBot() {
            if (isChess()) chess = new PhoneChess();
            else if (isCards()) cards = new PhoneColorCards();
            else if (isSea()) {
                sea = Battleship.manual();
                fleetVertical = false;
            }
            else tic = new TicTacToe();
            clearSelection();
            cardPage = 0;
        }

        void exitBot() { tic = null; sea = null; chess = null; cards = null; clearSelection(); cardPage = 0; }
        void clearSelection() { selected = promotion = -1; chooseColor = false; }

        Battleship.Setup seaSetup() {
            if (sea != null) return sea.setup();
            var match = match();
            if (!isSea() || offline() || match == null || !match.placingFleet()) return null;
            if (!fleetMatch.equals(match.id())) {
                fleetDraft = new Battleship.Setup();
                fleetMatch = match.id();
                fleetVertical = false;
            }
            return fleetDraft;
        }

        boolean play(int cell) {
            if (chess != null) return chess.play(PhoneChess.Move.decode(cell));
            if (cards != null) return cards.play(cell);
            return sea != null ? sea.fire(cell) : tic.play(cell);
        }

        int cell(int cell, boolean own) {
            if (chess != null) return chess.cell(cell);
            if (sea != null) return own ? sea.player(cell) : sea.opponent(cell);
            if (tic != null) return tic.cell(cell);
            return (own ? match().fleet() : match().board()).get(cell);
        }

        String result() {
            int winner = chess != null ? chess.winner() : cards != null ? cards.winner()
                    : sea != null ? (sea.won() ? 1 : 2) : tic.winner();
            return matchResult(winner, 1, "Бот выиграл");
        }

        int seat() { return offline() ? 1 : match().seat(); }
        int square(int screenCell) { return seat() == 1 ? screenCell : PhoneChess.CELLS - 1 - screenCell; }
        boolean check() { return isChess() && (chess != null ? chess.check() : match().check()); }
        List<PhoneChess.Move> chessMoves() { return chess != null ? chess.moves() : match().moves(); }
        List<Integer> hand() { return cards != null ? cards.hand() : match().board(); }
        int topCard() { return cards != null ? cards.top() : match().topCard(); }
        int color() { return cards != null ? cards.color() : match().color(); }
        int otherCards() { return cards != null ? cards.otherCount() : match().otherCount(); }

        static String matchResult(int winner, int seat, String loss) {
            return winner == 0 ? "Ничья" : winner == seat ? "Вы выиграли" : loss;
        }
    }

    private final Map<String, TableGame> tableGames = new HashMap<>();

    private TableGame tableGame(String id) { return tableGames.computeIfAbsent(id, TableGame::new); }

    void acceptTableGames() {
        for (String id : BoardGameRelay.APPS) {
            var game = tableGame(id);
            var view = BoardGameRelay.view(id);
            if (game.view.equals(view)) continue;
            if (!game.offline() && !Objects.equals(game.view.match(), view.match())) game.clearSelection();
            game.view = view;
            if (app.equals(id) && !game.offline()) {
                if (!view.error().isEmpty()) status(view.error());
                rebuildWidgets();
            }
        }
    }

    private boolean tableContact(PhoneData.Contact contact) {
        return !contact.id().startsWith("g:") && !contact.id().equals(data.self());
    }

    private String tableName(BoardGameRelay.Match match) {
        return data.contacts().stream().filter(c -> c.id().equals(match.peer()))
                .map(PhoneData.Contact::name).findFirst().orElse("Соперник");
    }

    private void tableSend(TableGame game, String action, String target, int cell) {
        if (!BoardGameRelay.send(game.id, game.match(), action, target, cell)) status(RelayClient.displayStatus());
    }

    private int tableEdge(TableGame game, int y, int width) {
        int side = game.side();
        int columns = game.isSea() ? 2 * side : side;
        return Math.max(8, Math.min(51, Math.min((width - 10) / columns, (top + ph - y - 100) / side)));
    }

    private int tableLeft(TableGame game, int edge) {
        return left + (pw - edge * game.side() * (game.isSea() ? 2 : 1) - (game.isSea() ? 8 : 0)) / 2;
    }

    private void tableWidgets(int x, int y, int width) {
        var game = tableGame(app);
        var match = game.match();
        if (!game.offline() && match == null) {
            int row = y + 22;
            if (game.isRace()) {
                button("Один", x, row, width, 28, () -> launchGame(PhoneGame.Kind.COURIER.ordinal()));
                row += 32;
            }
            boolean boardGame = !game.isRace() && !game.isPetRoom();
            if (boardGame) {
                button("С ботом", x, row, (width - 6) / 2, 28, () -> {
                    game.startBot();
                    rebuildWidgets();
                });
            }
            button("С другом", boardGame ? x + (width + 6) / 2 : x, row,
                    boardGame ? (width - 6) / 2 : width, 28,
                    () -> { game.chooseFriend = !game.chooseFriend; rebuildWidgets(); }).active = game.view.supported();
            if (game.chooseFriend && game.view.supported()) {
                var contacts = new ArrayList<PhoneScrollList.Row>();
                for (var c : data.contacts()) {
                    if (!tableContact(c)) continue;
                    contacts.add(new PhoneScrollList.Row(c.name(), c.online() ? "В сети" : "Не в сети",
                            "contacts", theme.accent(), "Пригласить", true,
                            () -> tableSend(game, "invite", c.id(), -1), "", null));
                }
                if (!contacts.isEmpty()) scrollList(contacts, row + 50, 56);
            }
            return;
        }
        if (!game.offline() && match.invited()) {
            if (match.seat() == 1) {
                button("Отменить приглашение", x, y + 60, width, 28, () -> tableSend(game, "cancel", "", -1));
            } else {
                button("Принять", x, y + 60, width, 28, () -> tableSend(game, "accept", "", -1));
                button("Отклонить", x, y + 94, width, 28, () -> tableSend(game, "decline", "", -1));
            }
            return;
        }
        if (game.isRace() || game.isPetRoom()) {
            socialGameWidgets(game, match, x, y, width);
            return;
        }
        var fleet = game.seaSetup();
        if (fleet != null) {
            fleetWidgets(game, fleet, x, y, width);
            return;
        }
        int side = game.side(), edge = tableEdge(game, y, width), boardLeft = tableLeft(game, edge);
        int boardY = y + (game.isSea() ? 46 : 33);
        boolean playing = game.offline() ? !game.finished() : match.canPlay();
        int actionY = boardY + side * edge + 8;
        if (game.isChess()) {
            chessWidgets(game, boardLeft, boardY, edge, playing);
            if (game.promotion >= 0) return;
            actionY += 10;
        } else if (game.isCards()) {
            cardWidgets(game, x, y, width, playing);
            actionY = y + 168;
        } else {
            for (int i = 0; i < side * side; i++) {
                int cell = i;
                String name = game.isSea() ? "Выстрел " + (char) ('A' + i % side) + (i / side + 1) : "Клетка " + (i + 1);
                button(name, boardLeft + i % side * edge, boardY + i / side * edge, edge, edge,
                        () -> playTableMove(game, cell)).hitOnly().active = playing && game.cell(i, false) == 0;
            }
        }
        if (game.offline()) {
            button("Ещё раз", x, actionY, (width - 6) / 2, 26, () -> { game.startBot(); rebuildWidgets(); });
            button("Режимы игры", x + (width + 6) / 2, actionY, (width - 6) / 2, 26,
                    () -> { game.exitBot(); rebuildWidgets(); });
        } else if (match.finished()) {
            button("Новая партия", x, actionY, width, 26, () -> {
                game.ignored = match.id();
                game.chooseFriend = true;
                rebuildWidgets();
            });
        } else {
            button("Сдаться", x, actionY, width, 26, () -> tableSend(game, "resign", "", -1));
        }
    }

    private void socialGameWidgets(TableGame game, BoardGameRelay.Match match, int x, int y, int width) {
        if (match.finished()) {
            button(game.isPetRoom() ? "Новое приглашение" : "Новая гонка", x, y + 98, width, 28, () -> {
                game.ignored = match.id();
                game.chooseFriend = true;
                rebuildWidgets();
            });
            return;
        }
        if (game.isPetRoom()) {
            String[] care = {"Кормить", "Играть", "Отдых"};
            int step = (width + 4) / 3;
            for (int i = 0; i < care.length; i++) {
                int action = i;
                button(care[i], x + step * i, top + ph - 91, step - 4, 28,
                        () -> tableSend(game, "care", "", action));
            }
            button("Закрыть общий уход", x, top + ph - 58, width, 26, () -> tableSend(game, "resign", "", -1));
            return;
        }
        if (match.canPlay()) {
            boolean retry = match.id().equals(raceMatchId) && raceScore >= 0;
            button(retry ? "Отправить результат" : "Начать заезд", x, y + 68, width, 29, () -> {
                if (retry) tableSend(game, "finish", "", raceScore);
                else launchRace(game);
            });
        }
        button("Сдаться", x, y + 108, width, 26, () -> tableSend(game, "resign", "", -1));
    }

    private void playTableMove(TableGame game, int move) {
        game.clearSelection();
        if (!game.offline()) tableSend(game, game.move(), "", move);
        else game.play(move);
        rebuildWidgets();
    }

    private void tableRender(GuiGraphicsExtractor g, int y, int width, double mouseX, double mouseY) {
        var game = tableGame(app);
        var match = game.match();
        int centerX = left + pw / 2;
        if (!game.offline() && match == null) {
            String label = !game.view.supported() ? "Онлайн-игра требует обновлённый MAX"
                    : game.chooseFriend && data.contacts().stream().noneMatch(this::tableContact)
                    ? "Добавьте друга в контакты MAX" : "Выберите режим игры";
            PhoneTypography.centered(g, font, label, centerX, y + 3, 10, width, theme.muted());
            return;
        }
        if (game.isPetRoom() && !match.invited() && !match.finished()) {
            var needs = match.board();
            petRender(g, left + 16, y, width, new PocketPet.Needs(needs.get(0), needs.get(1), needs.get(2), needs.get(3)), true);
            return;
        }
        String name = game.offline() ? "Вы против бота" : tableName(match);
        if (game.isChess()) name += game.seat() == 1 ? " · Белые" : " · Чёрные";
        if (app.equals(BoardGameRelay.TIC_TAC_TOE)) name += game.seat() == 1 ? " · ×" : " · ○";
        var fleet = game.seaSetup();
        String status = fleet != null ? "Расстановка флота" : game.offline() ? (game.finished() ? game.result() : "Ваш ход")
                : switch (match.state()) {
                    case "invited" -> match.seat() == 1 ? "Ждём ответа" : "Приглашение в игру";
                    case "playing" -> match.canPlay() ? "Ваш ход" : "Ход соперника";
                    default -> game.isPetRoom() ? "Общий уход завершён"
                            : TableGame.matchResult(match.winner(), match.seat(), "Соперник выиграл");
                };
        if (game.check() && (game.offline() ? !game.finished() : !match.finished())) status += " · Шах";
        PhoneTypography.centered(g, font, name, centerX, y + 2, 12, width, theme.text());
        PhoneTypography.centered(g, font, status, centerX, y + 17, 10, width, theme.muted());
        if (!game.offline() && match.invited()) return;
        if (fleet != null) {
            fleetRender(g, game, fleet, y, width, mouseX, mouseY);
            return;
        }
        if (game.isRace()) {
            int yours = match.board().get(match.seat() - 1), peer = match.board().get(2 - match.seat());
            PhoneTypography.centered(g, font, "Вы " + scoreLabel(yours) + " · Друг " + scoreLabel(peer),
                    centerX, y + 39, 12, width, theme.text());
            return;
        }
        if (game.isPetRoom()) return;
        int edge = tableEdge(game, y, width), boardLeft = tableLeft(game, edge);
        if (game.isChess()) {
            chessRender(g, game, boardLeft, y + 33, edge);
            return;
        }
        if (game.isCards()) {
            cardRender(g, game, left + 16, y, width);
            return;
        }
        if (game.isSea()) {
            int side = game.side() * edge;
            PhoneTypography.centered(g, font, "Соперник", boardLeft + side / 2, y + 32, 9, side, theme.muted());
            PhoneTypography.centered(g, font, "Ваш флот", boardLeft + side + 8 + side / 2, y + 32, 9, side, theme.muted());
            seaBoard(g, game, boardLeft, y + 46, edge, false);
            seaBoard(g, game, boardLeft + side + 8, y + 46, edge, true);
            return;
        }
        for (int i = 0; i < TicTacToe.CELLS; i++) {
            int cellX = boardLeft + i % 3 * edge, cellY = y + 33 + i / 3 * edge;
            int mark = game.cell(i, false);
            PhoneButton.rounded(g, cellX + 2, cellY + 2, edge - 4, edge - 4, 7, theme.card());
            if (mark != TicTacToe.EMPTY) {
                boolean cross = mark == TicTacToe.CROSS;
                PhoneTypography.centered(g, font, cross ? "×" : "○", cellX + edge / 2,
                        cellY + edge / 4, edge / 2, edge - 8, cross ? 0xffe98fd0 : 0xff75d7eb);
            }
        }
    }

    private static String scoreLabel(int score) { return score < 0 ? "—" : Integer.toString(score); }

    private int fleetEdge(int y, int width) {
        return Math.max(12, Math.min(37, Math.min(width - 22, top + ph - y - 168) / Battleship.SIDE));
    }

    private void fleetWidgets(TableGame game, Battleship.Setup fleet, int x, int y, int width) {
        int side = Battleship.SIDE, edge = fleetEdge(y, width), boardY = y + 59;
        int boardX = left + (pw - side * edge) / 2;
        boolean waiting = !game.offline() && game.match().fleetReady();
        if (!waiting) {
            for (int i = 0; i < Battleship.CELLS; i++) {
                int cell = i;
                String name = "Поставить корабль " + (char) ('A' + i % side) + (i / side + 1);
                button(name, boardX + i % side * edge, boardY + i / side * edge, edge, edge, () -> {
                    if (fleet.place(cell, game.fleetVertical)) rebuildWidgets();
                }).hitOnly().active = fleet.fits(cell, game.fleetVertical);
            }
        }
        int row = boardY + side * edge + 10, half = (width - 6) / 2;
        if (!waiting) {
            button(game.fleetVertical ? "Вертикально" : "Горизонтально", x, row, half, 25,
                    () -> { game.fleetVertical = !game.fleetVertical; rebuildWidgets(); }).active = fleet.nextLength() > 1;
            button("Убрать последний", x + half + 6, row, half, 25,
                    () -> { fleet.undo(); rebuildWidgets(); }).active = fleet.placed() > 0;
            button("Случайно", x, row + 30, half, 25, () -> { fleet.randomize(); rebuildWidgets(); });
            button("Флот готов", x + half + 6, row + 30, half, 25, () -> {
                if (game.offline()) {
                    game.sea.confirmFleet();
                    rebuildWidgets();
                } else if (!BoardGameRelay.sendFleet(game.match(), fleet)) status(RelayClient.displayStatus());
            }).active = fleet.complete();
        }
        button(game.offline() ? "Режимы игры" : "Выйти из партии", x, row + (waiting ? 0 : 59), width, 22, () -> {
            if (game.offline()) { game.exitBot(); rebuildWidgets(); }
            else tableSend(game, "resign", "", -1);
        }).transparent();
    }

    private void fleetRender(GuiGraphicsExtractor g, TableGame game, Battleship.Setup fleet, int y, int width,
                             double mouseX, double mouseY) {
        int side = Battleship.SIDE, edge = fleetEdge(y, width), boardY = y + 59;
        int boardX = left + (pw - side * edge) / 2;
        int end = side * edge;
        boolean waiting = !game.offline() && game.match().fleetReady();
        String message = waiting ? "Ждём флот соперника" : fleet.complete() ? "Можно начинать бой"
                : "Длина " + fleet.nextLength() + " · осталось кораблей " + fleet.remaining();
        PhoneTypography.centered(g, font, message, boardX + end / 2, y + 34, 10, width, theme.accentText());
        PhoneButton.rounded(g, boardX - 2, boardY - 2, end + 4, end + 4, 5, 0xff142e49);
        for (int i = 0; i < side; i++) {
            PhoneTypography.centered(g, font, Character.toString('A' + i), boardX + i * edge + edge / 2,
                    boardY - 10, 7, edge, theme.muted());
            PhoneTypography.centered(g, font, Integer.toString(i + 1), boardX - 9,
                    boardY + i * edge + (edge - 7) / 2, 7, 11, theme.muted());
        }
        int hoverCol = (int) Math.floor((mouseX - boardX) / edge), hoverRow = (int) Math.floor((mouseY - boardY) / edge);
        boolean overBoard = !waiting && hoverCol >= 0 && hoverCol < side && hoverRow >= 0 && hoverRow < side;
        boolean valid = overBoard && fleet.fits(hoverRow * side + hoverCol, game.fleetVertical);
        for (int cell = 0; cell < Battleship.CELLS; cell++) {
            int row = cell / side, col = cell % side, px = boardX + col * edge, py = boardY + row * edge;
            int ship = waiting ? game.match().fleet().get(cell) : fleet.cell(cell);
            int water = (row + col) % 2 == 0 ? 0xff214b6c : 0xff1d435f;
            g.fill(px + 1, py + 1, px + edge, py + edge, water);
            if (ship != 0) {
                PhoneButton.rounded(g, px + 3, py + 3, edge - 5, edge - 5, 4, 0xff8fc7c9);
                PhoneButton.rounded(g, px + edge / 4, py + edge / 4, edge / 2, edge / 2, 2, 0xff4b8c9f);
                if (!waiting && col > 0 && fleet.cell(cell - 1) == ship) {
                    g.fill(px - 3, py + edge / 3, px + 4, py + edge * 2 / 3, 0xff8fc7c9);
                }
                if (!waiting && row > 0 && fleet.cell(cell - side) == ship) {
                    g.fill(px + edge / 3, py - 3, px + edge * 2 / 3, py + 4, 0xff8fc7c9);
                }
            }
            int offset = game.fleetVertical ? row - hoverRow : col - hoverCol;
            boolean inLine = game.fleetVertical ? col == hoverCol : row == hoverRow;
            if (overBoard && inLine && offset >= 0 && offset < fleet.nextLength()) {
                PhoneButton.rounded(g, px + 2, py + 2, edge - 3, edge - 3, 4, valid ? 0xaf6ce4b5 : 0xbaf67d7f);
            }
        }
    }

    private void seaBoard(GuiGraphicsExtractor g, TableGame game, int x, int y, int edge, boolean own) {
        for (int i = 0; i < Battleship.CELLS; i++) {
            int xx = x + i % Battleship.SIDE * edge, yy = y + i / Battleship.SIDE * edge;
            int cell = game.cell(i, own);
            int color = switch (cell) {
                case Battleship.SHIP -> 0xff67aabb;
                case Battleship.HIT -> 0xfff0a373;
                case Battleship.SUNK -> 0xffbf5261;
                default -> 0xff1e4968;
            };
            PhoneButton.rounded(g, xx + 1, yy + 1, edge - 2, edge - 2, 2, color);
            if (cell == Battleship.MISS || cell == Battleship.HIT || cell == Battleship.SUNK) {
                PhoneTypography.centered(g, font, cell == Battleship.MISS ? "·" : "×",
                        xx + edge / 2, yy + 1, edge - 3, edge - 2, 0xfff8f6f3);
            }
        }
    }

    private static final String[] PIECE_NAMES = {"", "Пешка", "Конь", "Слон", "Ладья", "Ферзь", "Король"};

    private void chessWidgets(TableGame game, int x, int y, int edge, boolean playing) {
        var moves = game.chessMoves();
        if (game.promotion >= 0) {
            int buttonWidth = edge * 2 - 3;
            for (int kind = PhoneChess.KNIGHT; kind <= PhoneChess.QUEEN; kind++) {
                var move = new PhoneChess.Move(game.selected, game.promotion, kind);
                button(PIECE_NAMES[kind], x + (kind - PhoneChess.KNIGHT) * (buttonWidth + 4),
                        y + 8 * edge + 18, buttonWidth, 32, () -> playTableMove(game, move.code())).hitOnly().active = moves.contains(move);
            }
            return;
        }
        for (int i = 0; i < PhoneChess.CELLS; i++) {
            int square = game.square(i);
            int piece = game.cell(square, false);
            String label = "" + (char) ('a' + square % 8) + (8 - square / 8);
            if (piece != 0) label += " · " + PIECE_NAMES[Math.abs(piece)];
            button(label, x + i % 8 * edge, y + i / 8 * edge, edge, edge, () -> {
                var choices = moves.stream().filter(move -> move.from() == game.selected && move.to() == square).toList();
                if (choices.size() == 1) {
                    playTableMove(game, choices.getFirst().code());
                    return;
                }
                if (choices.size() > 1) game.promotion = square;
                else game.selected = game.selected == square ? -1 : square;
                rebuildWidgets();
            }).hitOnly().active = playing && moves.stream().anyMatch(move ->
                    move.from() == square || (move.from() == game.selected && move.to() == square));
        }
    }

    private void chessRender(GuiGraphicsExtractor g, TableGame game, int x, int y, int edge) {
        int side = 8 * edge;
        int checkedKing = game.check() ? (game.chess != null ? game.chess.turn() : game.match().turn()) : 0;
        checkedKing = checkedKing == 1 ? PhoneChess.KING : checkedKing == 2 ? -PhoneChess.KING : 0;
        boolean[] targets = new boolean[PhoneChess.CELLS];
        for (var move : game.chessMoves()) if (move.from() == game.selected) targets[move.to()] = true;
        PhoneButton.rounded(g, x - 4, y - 4, side + 8, side + 8, 5, 0xff263544);
        for (int i = 0; i < PhoneChess.CELLS; i++) {
            int square = game.square(i), piece = game.cell(square, false);
            int xx = x + i % 8 * edge, yy = y + i / 8 * edge;
            boolean pale = (i / 8 + i % 8) % 2 == 0;
            boolean checked = piece != 0 && piece == checkedKing;
            int background = checked ? 0xffd4857b : game.selected == square ? 0xffddaf66 : pale ? 0xffdfd1b8 : 0xff718693;
            g.fill(xx, yy, xx + edge, yy + edge, background);
            if (targets[square]) {
                int hint = pale ? 0xff7c705d : 0xff344a5c;
                int diameter = piece == 0 ? Math.max(4,edge / 5) : edge - 5;
                PhoneButton.circle(g, xx + edge / 2 - diameter / 2, yy + edge / 2 - diameter / 2, diameter, hint);
                if (piece != 0) PhoneButton.circle(g, xx + edge / 2 - diameter / 2 + 2,
                        yy + edge / 2 - diameter / 2 + 2, diameter - 4, background);
            }
            if (piece != 0) {
                PhoneIcons.chessPiece(g, piece, xx + edge / 2, yy + edge / 2, edge);
            }
            if (i % 8 == 0) {
                PhoneTypography.centered(g, font, Integer.toString(8 - square / 8), x - 10,
                        yy + (edge - 7) / 2, 7, 12, theme.muted());
            }
            if (i / 8 == 7) {
                PhoneTypography.centered(g, font, Character.toString('a' + square % 8), xx + edge / 2,
                        y + side + 6, 8, edge, theme.muted());
            }
        }
        if (game.promotion >= 0) {
            int buttonWidth = edge * 2 - 3;
            int color = game.seat() == 1 ? 1 : -1;
            for (int kind = PhoneChess.KNIGHT; kind <= PhoneChess.QUEEN; kind++) {
                int xx = x + (kind - PhoneChess.KNIGHT) * (buttonWidth + 4);
                PhoneButton.rounded(g, xx, y + side + 18, buttonWidth, 32, 6, 0xffb7aa93);
                PhoneIcons.chessPiece(g, color * kind, xx + buttonWidth / 2, y + side + 34, 29);
            }
        }
    }

    private static final int CARDS_PER_PAGE = 10;
    private static final int[] CARD_COLORS = {0xffae4459, 0xff345eaa, 0xff297866, 0xff946322};
    private static final String[] CARD_COLORS_RU = {"Малиновый", "Синий", "Мятный", "Янтарный"};

    private static String cardName(int card) {
        if (card == PhoneColorCards.WILD) return "Любой цвет";
        return switch (PhoneColorCards.kind(card)) {
            case PhoneColorCards.SKIP -> "Пропуск";
            case PhoneColorCards.PICK_TWO -> "+2";
            default -> Integer.toString(PhoneColorCards.kind(card) + 1);
        };
    }

    private static int cardFill(int card) {
        return card == PhoneColorCards.WILD ? 0xff68517e : CARD_COLORS[card / PhoneColorCards.KINDS];
    }

    private void cardWidgets(TableGame game, int x, int y, int w, boolean playing) {
        int step = w / 5;
        if (game.chooseColor && playing) {
            for (int shade = 0; shade < CARD_COLORS.length; shade++) {
                int color = shade;
                button(CARD_COLORS_RU[shade], x + shade % 2 * (w / 2 + 2), y + 70 + shade / 2 * 31, w / 2 - 2, 27,
                        () -> playTableMove(game, PhoneColorCards.WILD * PhoneColorCards.COLORS + color))
                        .secondary(CARD_COLORS[shade], 0xffffffff);
            }
            button("Отмена", x, y + 134, w, 24, () -> { game.chooseColor = false; rebuildWidgets(); });
            return;
        }
        var hand = game.hand();
        int lastPage = Math.max(0, (hand.size() - 1) / CARDS_PER_PAGE);
        game.cardPage = Math.clamp(game.cardPage, 0, lastPage);
        int start = game.cardPage * CARDS_PER_PAGE;
        for (int i = start; i < Math.min(start + CARDS_PER_PAGE, hand.size()); i++) {
            int slot = i - start, card = hand.get(i);
            String label = card == PhoneColorCards.WILD ? cardName(card) : CARD_COLORS_RU[card / PhoneColorCards.KINDS] + " · " + cardName(card);
            button(label, x + slot % 5 * step, y + 73 + slot / 5 * 30, step - 3, 26, () -> {
                if (card == PhoneColorCards.WILD) {
                    game.chooseColor = true;
                    rebuildWidgets();
                } else {
                    playTableMove(game, card * PhoneColorCards.COLORS);
                }
            }).hitOnly().active = playing && PhoneColorCards.matches(card, game.topCard(), game.color());
        }
        button("Взять карту", x, y + 136, w - 76, 24, () -> playTableMove(game, PhoneColorCards.DRAW)).active = playing;
        if (lastPage > 0) {
            button("‹", x + w - 68, y + 136, 30, 24,
                    () -> { game.cardPage--; rebuildWidgets(); }).active = game.cardPage > 0;
            button("›", x + w - 32, y + 136, 30, 24,
                    () -> { game.cardPage++; rebuildWidgets(); }).active = game.cardPage < lastPage;
        }
    }

    private void cardRender(GuiGraphicsExtractor g, TableGame game, int x, int y, int w) {
        int top = game.topCard();
        PhoneButton.rounded(g, x, y + 34, 56, 31, 7, CARD_COLORS[game.color()]);
        PhoneTypography.centered(g, font, cardName(top), x + 28, y + 43, 12, 51, 0xffffffff);
        PhoneTypography.draw(g, font, PhoneTheme.label("У соперника: " + game.otherCards()), x + 65, y + 38, theme.text());
        PhoneTypography.draw(g, font, PhoneTheme.label(game.chooseColor ? "Выберите цвет" : CARD_COLORS_RU[game.color()]),
                x + 65, y + 52, theme.muted());
        if (game.chooseColor) return;
        var hand = game.hand();
        int start = game.cardPage * CARDS_PER_PAGE, step = w / 5;
        for (int i = start; i < Math.min(start + CARDS_PER_PAGE, hand.size()); i++) {
            int slot = i - start, card = hand.get(i);
            int xx = x + slot % 5 * step, yy = y + 73 + slot / 5 * 30;
            int fill = cardFill(card);
            if (!PhoneColorCards.matches(card, top, game.color())) fill = PhoneTheme.blend(fill, theme.surface(), .55);
            PhoneButton.rounded(g, xx, yy, step - 3, 26, 6, fill);
            String label = card == PhoneColorCards.WILD ? "Цвет" : PhoneColorCards.kind(card) == PhoneColorCards.SKIP ? "↻" : cardName(card);
            PhoneTypography.centered(g, font, label, xx + (step - 3) / 2, yy + 7, 13, step - 6, 0xffffffff);
        }
    }

    private com.google.gson.JsonObject fourView=new com.google.gson.JsonObject();
    private String fourInvited="";
    private boolean fourShowContacts;
    private record PhoneNotice(String title,String detail,String action,Runnable primary,Runnable secondary){}
    private PhoneNotice phoneNotice;

    private void fourAction(String action,String target,int column){
        var request=new com.google.gson.JsonObject();
        request.addProperty("op","four");request.addProperty("action",action);
        var match=fourMatch();
        if(match!=null)request.addProperty("id",match.get("id").getAsString());
        if(!target.isEmpty())request.addProperty("target",target);
        if(column>=0)request.addProperty("column",column);
        RelayClient.send(request);
    }
    private com.google.gson.JsonObject fourMatch(){return fourView.getAsJsonObject("match");}
    void acceptFour(com.google.gson.JsonObject state){
        if(Objects.equals(fourView,state))return;
        fourView=state;
        if(app.equals("four")){
            if(state.has("error"))status(state.get("error").getAsString());
            if(fourMatch()!=null&&!fourMatch().get("state").getAsString().equals("finished"))fourShowContacts=false;
            rebuildWidgets();
        }
    }
    private String fourName(com.google.gson.JsonObject match){
        String id=match.get("peer").getAsString();
        return data.contacts().stream().filter(c->c.id().equals(id)).map(PhoneData.Contact::name).findFirst().orElse("Соперник");
    }
    private void fourWidgets(int x,int y,int w){
        var match=fourMatch();
        if(match==null||fourShowContacts){
            var rows=new ArrayList<PhoneScrollList.Row>();
            if(!RelayClient.view.has("four"))return;
            for(var c:data.contacts())if(!c.id().startsWith("g:")&&!c.id().equals(data.self()))
                rows.add(new PhoneScrollList.Row(c.name(),c.online()?"В сети":"Не в сети","contacts",theme.accent(),"Пригласить",true,
                        ()->fourAction("invite",c.id(),-1),"",null));
            scrollList(rows,y+24,56);return;
        }
        String state=match.get("state").getAsString();
        int seat=match.get("seat").getAsInt();
        if(state.equals("invited")){
            if(seat==1)button("Отменить приглашение",x,y+88,w,29,()->fourAction("cancel","",-1));
            else {
                button("Принять",x,y+58,w,29,()->fourAction("accept","",-1));
                button("Отклонить",x,y+94,w,29,()->fourAction("decline","",-1));
            }
        }else if(state.equals("playing")){
            int edge=Math.min(27,(w-12)/7),start=left+(pw-edge*7)/2;
            for(int column=0;column<7;column++){
                final int selected=column;
                button("Столбец "+(column+1),start+column*edge,y+57,edge,edge*6,()->fourAction("drop","",selected)).hitOnly()
                        .active=match.get("turn").getAsInt()==seat&&match.getAsJsonArray("board").get(column).getAsInt()==0;
            }
            button("Сдаться",x,y+235,w,29,()->fourAction("resign","",-1));
        }else{
            button("Новая партия",x,y+235,w,29,()->{fourShowContacts=true;rebuildWidgets();});
        }
    }
    private void fourRender(GuiGraphicsExtractor g,int x,int y,int w){
        var match=fourMatch();
        if(match==null||fourShowContacts){
            String label=!RelayClient.view.has("four")?"Подключите обновлённый сервис MAX":
                    data.contacts().stream().noneMatch(c->!c.id().startsWith("g:")&&!c.id().equals(data.self()))?"Добавьте соперника в контакты MAX":"Выберите соперника";
            PhoneTypography.centered(g,font,label,left+pw/2,y+5,10,w,theme.muted());return;
        }
        String state=match.get("state").getAsString();
        int seat=match.get("seat").getAsInt(),winner=match.get("winner").getAsInt();
        String hint=switch(state){
            case "invited" -> seat==1?"Ждём ответа":"Приглашение в игру";
            case "playing" -> match.get("turn").getAsInt()==seat?"Ваш ход":"Ход соперника";
            default -> winner==0?(java.util.stream.StreamSupport.stream(match.getAsJsonArray("board").spliterator(),false).anyMatch(cell->cell.getAsInt()==0)?"Партия завершена":"Ничья"):winner==seat?"Вы выиграли":"Соперник выиграл";
        };
        PhoneTypography.left(g,font,fourName(match),x+2,y+5,15,w-27,theme.text());
        PhoneButton.circle(g,x+w-15,y+7,12,seat==1?0xffef6668:0xfff3ca5e);
        PhoneTypography.left(g,font,hint,x+2,y+25,11,w-4,theme.muted());
        if(state.equals("invited"))return;
        int edge=Math.min(27,(w-12)/7),start=left+(pw-edge*7)/2,topBoard=y+57;
        PhoneButton.rounded(g,start-5,topBoard-5,edge*7+10,edge*6+10,10,0xff254c82);
        var board=match.getAsJsonArray("board");
        for(int row=0;row<6;row++)for(int col=0;col<7;col++){
            int tile=board.get(row*7+col).getAsInt();
            PhoneButton.circle(g,start+col*edge+3,topBoard+row*edge+3,edge-6,
                    tile==1?0xffef6668:tile==2?0xfff3ca5e:0xff132944);
        }
    }

    private boolean noticeVisible(){return phoneNotice!=null&&!locked&&closingAt==0&&comms.phase().equals("idle");}
    private int noticeX(){return left+18;}
    private int noticeY(){return top+(ph-108)/2;}
    private void showNotices(){
        if(locked||laptop||closingAt!=0||!comms.phase().equals("idle")||phoneNotice!=null)return;
        String pendingContactNotice=PhoneClient.nextContactNotice();
        if(pendingContactNotice!=null){
            phoneNotice=new PhoneNotice("Обмен контактами",pendingContactNotice+" предлагает обменяться контактами в MAX.",
                    "Открыть",()->go("contactrequests"),()->{});
            return;
        }
        for (String id : BoardGameRelay.APPS) {
            var game = tableGame(id);
            var invite = game.match();
            if (invite != null && invite.invited() && invite.seat() == 2 && !invite.id().equals(game.noticed)
                    && (!app.equals(id) || game.offline())) {
                game.noticed = invite.id();
                phoneNotice = new PhoneNotice(BoardGameRelay.title(id), tableName(invite) + " приглашает вас сыграть.",
                        "К игре", () -> { game.exitBot(); go(id); }, () -> {});
                return;
            }
        }
        var match=fourMatch();
        if(match!=null&&match.get("state").getAsString().equals("invited")&&match.get("seat").getAsInt()==2){
            String id=match.get("id").getAsString();
            if(!fourInvited.equals(id)&&!app.equals("four")){
                fourInvited=id;phoneNotice=new PhoneNotice("4 в ряд",fourName(match)+" приглашает вас сыграть.",
                        "К игре",()->go("four"),()->{});return;
            }
        }
        var update=UpdateFeed.available(installedVersion);
        if(!updateNotified&&update!=null&&!lastUpdateNotice.equals(update.version())){
            updateNotified=true;lastUpdateNotice=update.version();
            if(!app.equals("updates"))phoneNotice=new PhoneNotice("Обновление TurboMobile",
                    "Доступна версия "+update.version()+".","Подробнее",()->go("updates"),()->{});
        }
    }
    private void noticeAction(boolean primary){
        PhoneNotice current=phoneNotice;
        phoneNotice=null;
        if(primary)current.primary.run();else current.secondary.run();
    }
    private void drawNotice(GuiGraphicsExtractor g){
        if(!noticeVisible())return;
        g.nextStratum();
        PhoneButton.rounded(g,left,top,pw,ph,PhoneStyle.screenRadius(theme.device),0x9c000000);
        int x=noticeX(),y=noticeY(),w=pw-36;
        PhoneButton.rounded(g,x,y,w,108,12,theme.dark?0xff242833:0xfff7f7fb);
        PhoneTypography.centered(g,font,phoneNotice.title,left+pw/2,y+13,14,w-20,theme.text());
        var lines=font.split(PhoneTheme.label(phoneNotice.detail),w-24);
        for(int i=0;i<Math.min(3,lines.size());i++)
            PhoneTypography.draw(g,font,lines.get(i),left+(pw-font.width(lines.get(i)))/2,y+37+i*11,theme.muted());
        g.fill(x,y+76,x+w,y+77,theme.muted()&0x40ffffff);
        g.fill(x+w/2,y+77,x+w/2+1,y+107,theme.muted()&0x40ffffff);
        PhoneTypography.centered(g,font,"Позже",x+w/4,y+88,11,w/2-10,theme.accentText());
        PhoneTypography.centered(g,font,phoneNotice.action,x+w*3/4,y+88,11,w/2-10,theme.accentText());
    }

    private PhoneWebcam camera;
    private final PhoneCameraPreview cameraPreview=new PhoneCameraPreview();
    private PhoneMediaAudio.Recording voiceRecording;
    private long cameraStarted,voiceStarted,faceScanAt;
    private boolean voiceSendRequested,voiceUploading,roundUploading;
    private VoiceTarget voiceTarget;
    private String cameraHint="";
    private PhoneMediaAudio.Playback mediaSound;
    private byte[] roundDraft;
    private String roundRef="",roundRecipient="",roundRoom="",roundAccount="",roundEndpoint="";
    private final PhoneRoundView roundView=new PhoneRoundView();
    private long roundStarted;

    private String cameraError(Throwable error){
        if(error instanceof java.util.concurrent.CompletionException&&error.getCause()!=null)error=error.getCause();
        return error instanceof java.io.IOException&&error.getMessage()!=null?error.getMessage():"Webcam недоступен";
    }
    private void cancelCamera(){
        if(camera!=null){camera.close();camera=null;}
        cameraPreview.close();
    }
    private void openFacePreview(){
        goNow("facepreview");
        startFacePreview();
    }
    private void startFacePreview(){
        faceScanAt=0;
        cancelCamera();
        cameraStarted=System.currentTimeMillis();
        cameraHint="";
        try{camera=new PhoneWebcam(65);}
        catch(ReflectiveOperationException|java.io.IOException|LinkageError error){cameraHint=cameraError(error);}
    }
    private void simulateFaceRegistration(){
        if(faceScanAt!=0)return;
        faceScanAt=System.currentTimeMillis();
        rebuildWidgets();
    }
    private void stopAudio(){
        if(mediaSound!=null){mediaSound.close();mediaSound=null;}
        voiceRef="";
    }
    private void playAudio(byte[] bytes){
        stopAudio();
        if(bytes.length==0)return;
        try{mediaSound=PhoneMediaAudio.play(bytes);}
        catch(javax.sound.sampled.LineUnavailableException|RuntimeException e){status("Звук недоступен");}
    }
    private RoundMessages.Clip readMedia(String ref){
        Path path=PhotoMessages.roundPath(ref);
        try{
            if(path!=null&&Files.size(path)<=48_000)return RoundMessages.unpack(Files.readAllBytes(path));
        }catch(java.io.IOException ignored){}
        return null;
    }
    private record VoiceTarget(String contact,String room,String account,String endpoint) {
        static VoiceTarget current(String contact){
            return new VoiceTarget(contact,RelayClient.room,RelayClient.account,RelayClient.endpoint);
        }
    }
    private void startVoice(){
        if(!conversation()||voiceRecording!=null)return;
        if(!RelayClient.readyForAttachments()){status(RelayClient.displayStatus());return;}
        stopAudio();chatTools=false;
        voiceTarget=VoiceTarget.current(contact);
        voiceStarted=System.currentTimeMillis();
        var active=new PhoneMediaAudio.Recording(RoundMessages.VOICE_SECONDS);
        voiceRecording=active;
        active.started.whenComplete((started,error)->minecraft.execute(()->{
            if(voiceRecording==active&&error==null)rebuildWidgets();
        }));
        active.result.whenComplete((audio,error)->minecraft.execute(()->{
            if(voiceRecording!=active)return;
            if(error!=null){cancelVoice();status(cameraError(error));}
            else if(voiceSendRequested)sendVoiceBytes(audio);
            rebuildWidgets();
        }));
        rebuildWidgets();
    }
    private void sendVoice(){
        if(voiceRecording==null||voiceSendRequested||voiceUploading)return;
        if(voiceRecording.result.isCompletedExceptionally())return;
        if(voiceRecording.result.isDone()){
            byte[] audio=voiceRecording.result.getNow(null);
            if(audio!=null)sendVoiceBytes(audio);
        }else{
            voiceSendRequested=true;
            voiceRecording.close();
        }
        rebuildWidgets();
    }
    private void sendVoiceBytes(byte[] audio){
        voiceSendRequested=false;
        if(!voiceTarget.equals(VoiceTarget.current(contact))){
            cancelVoice();status("Соединение изменилось. Запишите голосовое заново");return;
        }
        if(audio.length==0){cancelVoice();status("Голосовая запись пуста");return;}
        var active=voiceRecording;
        try{
            byte[] bytes=RoundMessages.pack(new byte[0],audio);
            voiceUploading=RelayClient.photo(contact,PhotoMessages.roundParts(bytes),failure->{
                if(voiceRecording!=active)return;
                voiceUploading=false;
                if(failure==null){cancelVoice();status("Голосовое отправлено");}
                else status("Голосовое · "+failure);
                rebuildWidgets();
            });
            if(!voiceUploading)status(RelayClient.displayStatus());
        }catch(Exception error){status("Не удалось отправить голосовое");}
    }
    private void cancelVoice(){
        if(voiceRecording!=null){voiceRecording.close();voiceRecording=null;}
        voiceTarget=null;voiceSendRequested=voiceUploading=false;
    }
    private void playVoice(String ref){
        if(ref.equals(voiceRef)&&mediaSound!=null&&mediaSound.isRunning()){stopAudio();return;}
        var clip=readMedia(ref);
        if(clip==null||clip.atlas().length!=0){status("Голосовое недоступно");return;}
        playAudio(clip.audio());
        voiceRef=ref;
    }
    private void openRoundComposer(){
        if(!RelayClient.readyForAttachments()){status(RelayClient.displayStatus());return;}
        if(minecraft.player==null||minecraft.level==null||!comms.phase().equals("idle"))return;
        if(PhoneWallMount.mounted()){status("Сначала сними телефон со стены (Y)");return;}
        chatTools=false;roundRecipient=contact;roundRef="";
        roundRoom=RelayClient.room;roundAccount=RelayClient.account;roundEndpoint=RelayClient.endpoint;
        worldPhotoBack="max";
        worldPhoto=new PhoneWorldPhoto(minecraft, ignored->{});
        worldPhoto.flip();
        go("round");
    }
    private void recordRound(){
        var view=worldPhoto;
        if(view==null||view.recordingRound()||roundUploading)return;
        stopAudio();roundDraft=null;roundClip=null;roundView.close();
        view.recordRound((bytes,error)->{
            if(worldPhoto!=view)return;
            if(minecraft.gui.screen()!=this||closingAt!=0)return;
            if(error==null){
                try{
                    roundClip=RoundMessages.unpack(bytes);roundDraft=bytes;
                    roundView.load(roundClip.atlas());roundStarted=0;
                    if(roundClip.audio().length==0)status("Кружок записан без звука · микрофон недоступен");
                }catch(java.io.IOException failure){status("Не удалось открыть запись кружка");}
            }else status("Не удалось записать кружок");
            rebuildWidgets();
        });
        rebuildWidgets();
    }
    private void sendRound(){
        if(roundUploading||roundDraft==null||roundRecipient.isEmpty()||!roundRecipient.equals(contact))return;
        if(!roundRoom.equals(RelayClient.room)||!roundAccount.equals(RelayClient.account)||!roundEndpoint.equals(RelayClient.endpoint)){
            status("Соединение изменилось. Запишите кружок заново");return;
        }
        var bytes=roundDraft;
        try{
            roundUploading=RelayClient.photo(roundRecipient,PhotoMessages.roundParts(bytes),failure->{
                if(roundDraft!=bytes)return;
                roundUploading=false;
                if(failure==null){go("max");status("Кружок отправлен");}
                else{status("Кружок · "+failure);rebuildWidgets();}
            });
            if(!roundUploading)status(RelayClient.displayStatus());
            rebuildWidgets();
        }catch(Exception error){status("Не удалось отправить кружок");}
    }
    private RoundMessages.Clip roundClip;
    private void playRound(String ref){
        stopAudio();roundView.close();
        roundRecipient="";roundRef=ref;
        roundClip=readMedia(ref);
        if(roundClip!=null){
            roundView.load(roundClip.atlas());
            replayRound();
        }
        goNow("round");
    }
    private void replayRound(){
        if(roundClip==null)return;
        playAudio(roundClip.audio());
        roundStarted=System.currentTimeMillis();
    }
    private void closeRound(){
        stopAudio();roundView.close();
        roundClip=null;roundDraft=null;roundRef="";roundRecipient="";roundUploading=false;
    }

    private boolean spyAllowed,watched,vpnConnecting;
    private int vpnStartedTick;private boolean vpnRolled;private long bootAt;
    private boolean vpnMaxBanner(){return !vpnConnecting||((ticks-vpnStartedTick)/120)%2==0;}
    private String spyOwner="",spyTarget="";
    private List<PhoneData.Contact> spyOwners=List.of(),spyChats=List.of();
    private final List<PhoneData.Message> spyMessages=new ArrayList<>();
    private boolean spyMore,spyLoading;
    private long spyRequestAt;

    private void spyRefresh(){spyLoading=true;spyRequestAt=System.currentTimeMillis();request("spy",spyOwner,spyTarget,0);}
    private void spyOpen(String owner,String target,String screen){spyOwner=owner;spyTarget=target;spyMessages.clear();spyMore=false;go(screen);spyRefresh();}

    private PhoneComms.State comms=PhoneClient.comms.state;
    private final PhoneTheme theme;
    private String app="home",contact="",draft="",status="",picture="";
    private String callTarget="",callBack="max";
    private String photoRecipient="";
    private String mediaBack="gallery",mediaShareBack="photo",videoTransferId="";
    private Path localVideo;
    private final PhoneVideoView videoView=new PhoneVideoView();
    private PhoneWorldPhoto worldPhoto;
    private PhoneButton cameraShutter;
    private String worldPhotoBack="home";
    private boolean photoDragging;
    private boolean photoGrid;
    private boolean sendingPhoto;
    private int left,top,pw,ph,page,ticks;
    private double chatScroll,chatTarget,contactScroll,contactTarget,scrollLimit;
    private boolean draggingScroll;
    private long lastFrame;
    private String voiceRef="";
    private final List<Hit> contentHits=new ArrayList<>();
    private net.minecraft.client.gui.components.AbstractWidget contactNavigation;
    private String focusedContact = "";
    private record Hit(int x,int y,int w,int h,Runnable action){
        boolean contains(double px,double py){return px>=x&&px<x+w&&py>=y&&py<y+h;}
    }
    private record Bubble(PhoneData.Message message,int x,int y,int width,int height){}
    private record ChatLayout(List<Bubble> bubbles,int height){}
    private float uiScale=1;
    private final boolean laptop;
    private final LaptopDevices.Profile computer;
    private final LaptopHardware hardware;
    private boolean windowsDesktop(){return laptop&&!computer.android();}
    boolean oldComputer(){return computer==LaptopDevices.OLD;}
    private int casing(){return oldComputer()||computer==KsepsMonitors.OLD_MONITOR?0xff938e82:0xff3e4042;}
    private int closeDuration(){
        if(hardware!=null)return 650;
        if(closingHinge<=0)return 230;
        return hasMovingLeaf() ? PhoneFold.HINGE_DURATION_MS+PhoneFold.RETRACT_MS : 400;
    }
    private double foldBeforeRetractFraction(){
        return hasMovingLeaf() ? PhoneFold.HINGE_DURATION_MS/(double)closeDuration() : .60;
    }
    private float lidProgress(){return opening()*(closingAt==0?1:1-PhoneLock.ease((System.currentTimeMillis()-closingAt)/(double)closeDuration()));}
    boolean laptopExpanded(){return theme.laptopExpanded;}
    void toggleLaptopFold(){
        if(hardware==null||closingAt>0)return;
        hardware.release();theme.laptopExpanded=!theme.laptopExpanded;theme.save();rebuildWidgets();
    }
    private int foldButtonWidth(){return Math.min(112,Math.max(64,width/5));}
    private int foldButtonX(){return Math.round(width/2f+387*phoneScale())+10;}
    private int foldButtonY(){return height/2-17;}
    private boolean foldButtonHit(double x,double y){return hardware!=null&&x>=foldButtonX()&&x<foldButtonX()+foldButtonWidth()&&y>=foldButtonY()&&y<foldButtonY()+34;}
    private void foldButtonDraw(GuiGraphicsExtractor g,int mx,int my){
        if(hardware==null||closingAt>0||opening()<.99f)return;
        int x=foldButtonX(),y=foldButtonY(),w=foldButtonWidth();
        PhoneButton.rounded(g,x,y,w,34,5,foldButtonHit(mx,my)?0xff465268:0xff252a32);
        if(laptopExpanded()){
            PhoneTypography.keyLabel(g,"Согнуть",x+w/2,y+7,w-12,0xfff0f3f7);
            PhoneTypography.keyLabel(g,"наполовину",x+w/2,y+20,w-12,0xfff0f3f7);
        }else PhoneTypography.keyLabel(g,"Развернуть",x+w/2,y+13,w-12,0xfff0f3f7);
    }
    private int hardwareOffset(){return hardware==null?0:laptopExpanded()?255:45;}
    private boolean laptopStart,laptopPower,laptopAllApps,laptopRestored,windowDragging;
    private int windowX,windowY;private double windowDragX,windowDragY;
    private boolean doomFullscreen,doomSettings,doomControls,doomOverlay=true;
    private void doomFullscreen(){if(handDisplay)return;doomCapture(false);doomFullscreen=!doomFullscreen;doomOverlay=true;doomSettings=false;rebuildWidgets();}
    private void doomWidgets(int x,int y,int width){
        int gap=4,bw=(width-gap*2)/3;
        button("Меню",x,y,bw,24,()->{if(doom!=null)doom.tap(1);});
        button("Настройки",x+bw+gap,y,bw,24,()->{doomCapture(false);doomControls=false;doomSettings=!doomSettings;rebuildWidgets();});
        button("Играть",x+2*(bw+gap),y,width-2*(bw+gap),24,()->{doomSettings=false;doomControls=false;doomOverlay=false;doomCapture(true);rebuildWidgets();});
        if(!handDisplay)button(doomFullscreen?"Выйти из полного экрана":"Полный экран",x,y+28,(width-gap)/2,24,this::doomFullscreen);
        button("Управление",x+(width+gap)/2,y+28,(width-gap)/2,24,()->{doomCapture(false);doomSettings=false;doomControls=!doomControls;rebuildWidgets();});
        if(doomSettings){
            if (handDisplay) handFileWidgets(x, top+214, width, "Путь к IWAD", this::importWad);
            else button("Выбрать свой IWAD…",x,doomFullscreen?y+198:top+214,width,24,this::chooseWad);
            addRenderableWidget(new PhoneDoomSlider(x,doomFullscreen?y+64:top+80,width,theme,false,v->{theme.doomVolume=v;theme.save();if(doom!=null)doom.volume(v);}));
            addRenderableWidget(new PhoneDoomSlider(x,doomFullscreen?y+130:top+146,width,theme,true,v->{theme.doomSensitivity=v;theme.save();if(doom!=null)doom.sensitivity(v);}));
        }
    }
    private void doomFullscreenRender(GuiGraphicsExtractor g,int mx,int my,float partial){
        g.fill(0,0,width,height,0xff000000);
        int inset=doomOverlay?64:0,gameWidth=Math.min(width,(height-inset)*4/3);
        if(doom!=null)doom.draw(g,(width-gameWidth)/2,inset+(height-inset-gameWidth*3/4)/2,gameWidth);
        if(doomSettings)PhoneButton.rounded(g,8,64,Math.min(300,width-16),190,8,theme.bg());
        if(doomControls)doomControls(g,8,64,Math.min(300,width-16));
        if(doomOverlay)super.extractRenderState(g,mx,my,partial);
    }
    private void doomControls(GuiGraphicsExtractor g,int x,int y,int w){
        PhoneButton.rounded(g,x,y,w,150,8,theme.bg());
        String[] lines={"F8 — захват мыши: вкл. / выкл.","F9 — полный экран: вкл. / выкл.","Esc / F10 — вернуть панель","Играть — скрыть панель и захватить мышь","W A S D — движение · мышь — поворот","ЛКМ / Space — выстрел · 1–9 — оружие"};
        for(int i=0;i<lines.length;i++)PhoneTypography.left(g,font,lines[i],x+10,y+10+i*22,12,w-20,theme.text());
    }
    private String laptopSearch="",laptopLastApp="";
    private double desktopMouseX,desktopMouseY;
    private boolean landscape,requestedLandscape;
    private PhoneFold foldable;
    private boolean handsetUnfolded, hingeButtonPressed;
    private long hingeAt;
    private float closingHinge;

    private boolean hasMovingLeaf() {
        return foldable == PhoneFold.FLIP || foldable == PhoneFold.DUO;
    }
    private boolean flipCover() {
        return foldable==PhoneFold.FLIP&&!handsetUnfolded;
    }
    private boolean flipClosing() {
        return foldable == PhoneFold.FLIP
            && (closingAt != 0 ? closingHinge > 0 : !handsetUnfolded && hingeAt != 0);
    }
    private float handsetHinge() {
        long now=System.currentTimeMillis();
        if(closingAt!=0 && !fromHand){
            double fraction=(now-closingAt)/(closeDuration()*foldBeforeRetractFraction());
            float motion=hasMovingLeaf() ? PhoneFold.hingeEase(fraction) : PhoneLock.ease(fraction);
            return closingHinge*(1-motion);
        }
        if(hingeAt!=0){
            long elapsed=now-hingeAt;
            float motion=hasMovingLeaf()
                ? PhoneFold.hingeEase(elapsed/(double)PhoneFold.HINGE_DURATION_MS)
                : PhoneFold.progress(elapsed);
            return handsetUnfolded?motion:1-motion;
        }
        if(!fromHand&&foldable==PhoneFold.FLIP&&handsetUnfolded){
            return PhoneFold.hingeEase((now-openedAt)/(double)PhoneFold.HINGE_DURATION_MS);
        }
        return handsetUnfolded?1:0;
    }
    private boolean hingeMoving() {
        if(closingAt!=0)return closingHinge>0;
        if(hasMovingLeaf()){
            float hinge = handsetHinge();
            return handsetUnfolded ? hinge < 1 : hinge > 0;
        }
        return hingeAt!=0&&PhoneFold.progress(System.currentTimeMillis()-hingeAt)<1;
    }
    private int hingeButtonWidth() {return Math.max(36, Math.min(80, width/5));}
    private int hingeButtonX() {
        double angle=contentAngle();
        int panelHeight=flipCover()?220:ph;
        double halfWidth=(pw+12)*Math.abs(Math.cos(angle))/2+(panelHeight+12)*Math.abs(Math.sin(angle))/2;
        return Math.min(width - hingeButtonWidth() - 3,
                Math.round((float)(width/2d+halfWidth*phoneScale()))+6);
    }
    private int hingeButtonY() {
        return height/2-15+(flipCover()?Math.round(PhoneFold.DISPLAY_HEIGHT*phoneScale()/4):0);
    }
    private boolean hingeButtonHit(double x,double y) {
        return foldable!=null&&x>=hingeButtonX()&&x<hingeButtonX()+hingeButtonWidth()
            &&y>=hingeButtonY()&&y<hingeButtonY()+30;
    }
    private void toggleHandsetHinge() {
        handsetUnfolded=!handsetUnfolded;
        if (fromHand) PhoneHandMode.unfolded(handsetUnfolded);
        hingeAt=System.currentTimeMillis();
        lockGesture=false;
        homeGesture=false;
        draggedHome=pressedHome="";
        pageFrom=0;
        previousHome=-1;
        if(webPressed&&browser!=null)browser.mouse(502,0,0,webPressedButton);
        if(flipCover()){cancelCamera();cancelVoice();if(worldPhoto!=null)goNow(worldPhotoBack);}
        webPressed=webFocus=false;
        webTextFocus(false);
        rebuildWidgets();
    }
    private boolean canRotate(){return !handDisplay&&!laptop&&(foldable==null||foldable==PhoneFold.FLIP&&handsetUnfolded)&&Set.of("doom","browser","youtube").contains(app);}
    private void toggleOrientation(){requestedLandscape=!requestedLandscape;rebuildWidgets();}
    private float rotationFrom,rotationTo;
    private long rotationAt;
    private float phoneAngle(){if(laptop)return 0;float t=Math.clamp((System.currentTimeMillis()-rotationAt)/420f,0,1);t=t*t*(3-2*t);return rotationFrom+(rotationTo-rotationFrom)*t;}
    private boolean squareMonitor(){return computer==KsepsMonitors.OLD_MONITOR;}
    private int desktopHeight(){return squareMonitor()?760-28:440;}
    private int desktopCenterY(){return desktopHeight()/2+(squareMonitor()?14:0);}
    private float phoneScale(){
        if(squareMonitor())return (Math.min(width,height)-32)/780f;
        if(laptop)return Math.min((width-32-(hardware==null?0:2*(foldButtonWidth()+10)))/780f,(height-32)/(hardware==null?520f:laptopExpanded()?990f:590f));double a=phoneAngle(),c=Math.abs(Math.cos(a)),sn=Math.abs(Math.sin(a));
        if(foldable!=null){
            float bodyWidth=(foldable==PhoneFold.DUO
                    ? foldable.duoVisibleWidth(handsetHinge()) : foldable.openWidth)+12;
            float bodyHeight=PhoneFold.DISPLAY_HEIGHT+12;
            float usableWidth=Math.max(12,width-2*(hingeButtonWidth()+9));
            return Math.min(1f,(float)Math.min(usableWidth/(bodyWidth*c+bodyHeight*sn),
                (height-12)/(bodyHeight*c+bodyWidth*sn)));
        }
        int bodyWidth = melonPhone() ? melonScreenWidth() + 16 : 252;
        float fit=(float)Math.min((width-24)/(bodyWidth*c+456*sn),(height-24)/(456*c+bodyWidth*sn));float t=Math.clamp((float)(a/(Math.PI/2)),0,1);return Math.min(1,fit)*(1-t)+fit*t;}

    private boolean melonPhone() { return !laptop && PhoneHandset.MELON.equals(theme.device); }

    private static int melonScreenWidth() {
        return Math.round(440 * CallHandsetVisual.displayAspect(PhoneHandset.MELON, false));
    }
    private float contentAngle(){return phoneAngle()-(landscape?(float)Math.PI/2:0);}
    private double localX(double x,double y){if(handDisplay)return left+PhoneHandDisplay.pointer(x,y).x*pw;if(doomFullscreen&&app.equals("doom"))return x;double a=contentAngle(),dx=(x-width/2.0)/phoneScale(),dy=(y-height/2.0)/phoneScale()+hardwareOffset();return (laptop?desktopLeft()+380:left+pw/2.0)+dx*Math.cos(a)+dy*Math.sin(a);}
    private double localY(double x,double y){if(handDisplay)return top+PhoneHandDisplay.pointer(x,y).y*handHeight();if(doomFullscreen&&app.equals("doom"))return y;double a=contentAngle(),dx=(x-width/2.0)/phoneScale(),dy=(y-height/2.0)/phoneScale()+hardwareOffset();return (laptop?desktopTop()+desktopCenterY():top+ph/2.0)-dx*Math.sin(a)+dy*Math.cos(a);}
    private int webTop(){return 67;}
    private int webHeight(){return ph-webTop()-18;}
    private EditBox input,red,green,blue,discName,discUrl,wallpaperPath,groupName;
    private String wallpaperDraft="",groupDraft="";
    private EditBox handFilePath;
    private String handFileDraft = "";
    private final Set<String> selectedMembers=new LinkedHashSet<>();
    private final Map<String,List<PhoneData.Message>> history=new HashMap<>();
    private final Map<String,Boolean> historyMore=new HashMap<>();
    private final Map<String,PhoneData.Group> groups=new HashMap<>();
    private boolean historyLoading,wallpaperLoading,creatingChannel;
    private long historyRequest;
    public void acceptHistory(PhonePayload.History payload){
        int old=font==null?0:chatLayout().height();
        var merged=new ArrayList<>(history.getOrDefault(payload.target(),List.of()));for(var m:PhoneData.dialog(data.messages(),data.self(),payload.target()))if(!merged.contains(m))merged.add(m);for(var m:payload.messages())if(!merged.contains(m))merged.add(m);merged.sort(Comparator.comparingLong(PhoneData.Message::time));history.put(payload.target(),merged);
        historyMore.put(payload.target(),payload.more());var previous=groups.get(payload.target());if(payload.group()!=null)groups.put(payload.target(),payload.group());historyLoading=false;
        if(!Objects.equals(previous,payload.group())&&contact.equals(payload.target())&&font!=null)rebuildWidgets();
        if(contact.equals(payload.target())&&chatTarget>1&&font!=null){int delta=chatLayout().height()-old;chatScroll+=delta;chatTarget+=delta;}
    }
    private static boolean multiContact(PhoneData.Contact c){return c.name().startsWith("Группа · ")||c.name().startsWith("Канал · ");}
    private boolean groupContact(){return data.contacts().stream().anyMatch(c->c.id().equals(contact)&&multiContact(c));}
    private void older(){
        if(contact.isEmpty()||historyLoading||!historyMore.getOrDefault(contact,true))return;
        var messages=messages();String cursor=history.containsKey(contact)&&!messages.isEmpty()?PhoneData.cursor(messages.getFirst()):"";
        historyLoading=true;historyRequest=System.currentTimeMillis();request("history",contact,cursor,0);
    }
    private void importWallpaper(java.nio.file.Path path){
        if(wallpaperLoading)return;wallpaperLoading=true;status("Загрузка обоев…");
        Thread.ofVirtual().start(()->{try{String file=PhoneWallpapers.importFile(path);minecraft.execute(()->{wallpaperLoading=false;theme.customWallpaper=file;theme.save();status("Обои применены");if(minecraft.gui.screen()==this)rebuildWidgets();});}catch(Exception e){minecraft.execute(()->{wallpaperLoading=false;status(e instanceof java.io.IOException?e.getMessage():"Не удалось загрузить изображение");});}});
    }
    private void chooseWad(){
        Thread.ofPlatform().start(()->{try{
            String os=System.getProperty("os.name").toLowerCase(Locale.ROOT);String[] command;
            if(os.contains("win"))command=new String[]{"powershell","-NoProfile","-STA","-Command","[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false); Add-Type -AssemblyName System.Windows.Forms; $picker=New-Object System.Windows.Forms.OpenFileDialog; $picker.Filter='IWAD|*.wad;*.WAD'; if($picker.ShowDialog() -eq 'OK'){$picker.FileName}"};
            else if(os.contains("mac"))command=new String[]{"osascript","-e","POSIX path of (choose file with prompt \"Выберите Doom 1 IWAD\")"};
            else command=new String[]{"zenity","--file-selection","--title=Выберите Doom 1 IWAD","--file-filter=IWAD | *.wad *.WAD"};
            Process chooser;try{chooser=new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();}catch(java.io.IOException unavailable){if(os.contains("win")||os.contains("mac"))throw unavailable;chooser=new ProcessBuilder("kdialog","--getopenfilename",System.getProperty("user.home"),"*.wad *.WAD|IWAD").redirectError(ProcessBuilder.Redirect.DISCARD).start();}
            if(!chooser.waitFor(2,java.util.concurrent.TimeUnit.MINUTES)){chooser.destroyForcibly();return;}
            String file=chooser.exitValue()==0?new String(chooser.getInputStream().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).strip():null;
            if(file!=null&&!file.isBlank())minecraft.execute(()->importWad(java.nio.file.Path.of(file)));
        }catch(Throwable e){minecraft.execute(()->status("Вставьте путь к файлу или перетащите его в окно"));}});
    }
    private void importWad(java.nio.file.Path file){
        Thread.ofVirtual().start(()->{try {
            WadFiles.install(file,minecraft.gameDirectory.toPath().resolve("vaporworks/doom"));
            minecraft.execute(()->{if(doom!=null)doom.close();doom=new PhoneDoom();status("IWAD выбран: "+file.getFileName());rebuildWidgets();});
        }catch(Exception error){minecraft.execute(()->status(error.getMessage()));}});
    }
    private void chooseWallpaper(){
        Thread.ofPlatform().start(()->{try{
            String os=System.getProperty("os.name").toLowerCase(Locale.ROOT);String[] command;
            if(os.contains("win"))command=new String[]{"powershell","-NoProfile","-STA","-Command","[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false); Add-Type -AssemblyName System.Windows.Forms; $picker=New-Object System.Windows.Forms.OpenFileDialog; $picker.Filter='Images|*.png;*.jpg;*.jpeg'; if($picker.ShowDialog() -eq 'OK'){$picker.FileName}"};
            else if(os.contains("mac"))command=new String[]{"osascript","-e","POSIX path of (choose file with prompt \"Выберите обои PNG / JPG\")"};
            else command=new String[]{"zenity","--file-selection","--title=Выберите обои PNG / JPG","--file-filter=Изображения | *.png *.jpg *.jpeg"};
            Process chooser;try{chooser=new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();}catch(java.io.IOException unavailable){if(os.contains("win")||os.contains("mac"))throw unavailable;chooser=new ProcessBuilder("kdialog","--getopenfilename",System.getProperty("user.home"),"*.png *.jpg *.jpeg|Изображения").redirectError(ProcessBuilder.Redirect.DISCARD).start();}
            if(!chooser.waitFor(2,java.util.concurrent.TimeUnit.MINUTES)){chooser.destroyForcibly();return;}
            String file=chooser.exitValue()==0?new String(chooser.getInputStream().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).strip():null;
            if(file!=null)minecraft.execute(()->importWallpaper(java.nio.file.Path.of(file)));
        }catch(Throwable e){minecraft.execute(()->status("Вставьте путь к файлу или перетащите его в окно"));}});
    }
    @Override public void onFilesDrop(List<java.nio.file.Path> files){if(app.equals("doom")&&!files.isEmpty())importWad(files.getFirst());else if((app.equals("accent")||app.equals("wallpapers")||app.equals("settings"))&&!files.isEmpty())importWallpaper(files.getFirst());else if(app.equals("sounds")&&!files.isEmpty())PhoneClient.importRingtone(files.getFirst(),this);else if(app.equals("discwrite")&&!files.isEmpty())selectAudio(files.getFirst());else super.onFilesDrop(files);}

    private java.nio.file.Path discFile;
    private String discLyricsName="";
    private String discLyricsCheck(){
        try{return (String)Class.forName("ru.worldlyrics.media.DiscLyricsBridge").getMethod("check",String.class).invoke(null,discLyricsName);}
        catch(ReflectiveOperationException e){return "Установите WorldLyrics 1.7.2+";}
    }
    private boolean telegramNotice;
    private boolean discFileMode=true;
    private boolean musicImporting;
    private String musicImportStatus="";
    private void addMusic(){
        if(musicImporting)return;if(discFile==null){status("Выберите MP3 или WAV");return;}
        var file=discFile;String name=discName.getValue();musicImporting=true;musicImportStatus="Добавление…";rebuildWidgets();
        Thread.ofPlatform().daemon().start(()->{try{MusicLibrary.local().add(file,name);minecraft.execute(()->{musicImporting=false;discFile=null;discNameDraft="";musicImportStatus="";go("discs");status("Трек добавлен в библиотеку");});}catch(Exception e){minecraft.execute(()->{musicImporting=false;musicImportStatus=e.getMessage();rebuildWidgets();});}});
    }
    public void uploadChanged(){if(app.equals("discwrite"))rebuildWidgets();}
    private void selectAudio(java.nio.file.Path file){
        
        try{PhoneClient.audioExtension(file);long size=java.nio.file.Files.size(file);if(size<1||size>80_000_000)throw new java.io.IOException("Выберите MP3/WAV до 80 МБ");discFile=file;discFileMode=true;
            if(discName!=null)discNameDraft=discName.getValue();
            if(discNameDraft.isBlank()){String name=file.getFileName().toString();discNameDraft=name.substring(0,name.lastIndexOf('.'));if(discNameDraft.length()>64)discNameDraft=discNameDraft.substring(0,64);if(discName!=null)discName.setValue(discNameDraft);}
            BoomboxAudio.status="";rebuildWidgets();
        }catch(Exception e){status(e.getMessage()==null?"Не удалось открыть файл":e.getMessage());}
    }
    private void chooseAudio(){chooseAudio(false);}
    private void chooseAudio(boolean ringtone){
        Thread.ofPlatform().start(()->{try{
            String os=System.getProperty("os.name").toLowerCase(Locale.ROOT);String[] command;
            if(os.contains("win"))command=new String[]{"powershell","-NoProfile","-STA","-Command","[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false); Add-Type -AssemblyName System.Windows.Forms; $picker=New-Object System.Windows.Forms.OpenFileDialog; $picker.Filter='Audio|*.mp3;*.wav'; if($picker.ShowDialog() -eq 'OK'){$picker.FileName}"};
            else if(os.contains("mac"))command=new String[]{"osascript","-e","POSIX path of (choose file with prompt \"Выберите MP3 / WAV\")"};
            else command=new String[]{"zenity","--file-selection","--title=Выберите MP3 / WAV","--file-filter=Музыка | *.mp3 *.wav"};
            Process chooser;try{chooser=new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();}catch(java.io.IOException unavailable){if(os.contains("win")||os.contains("mac"))throw unavailable;chooser=new ProcessBuilder("kdialog","--getopenfilename",System.getProperty("user.home"),"*.mp3 *.wav|Музыка").redirectError(ProcessBuilder.Redirect.DISCARD).start();}
            if(!chooser.waitFor(2,java.util.concurrent.TimeUnit.MINUTES)){chooser.destroyForcibly();return;}
            String file=chooser.exitValue()==0?new String(chooser.getInputStream().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).strip():null;
            if(file!=null&&!file.isBlank())minecraft.execute(()->{
                if(minecraft.gui.screen()!=this)return;
                if(ringtone)PhoneClient.importRingtone(Path.of(file),this);
                else selectAudio(Path.of(file));
            });
        }catch(Throwable e){minecraft.execute(()->status("Перетащите MP3/WAV в окно игры"));}});
    }
    private int discSlot=-1;
    private PhoneButton purchase;
    private MusicLibrary.Track editingTrack;
    private String discNameDraft="",discUrlDraft="";
    private long statusUntil,spinStart,lastSpin;private boolean statusGesture;private double statusDownX,statusDownY,statusDx,statusDy;
    private String spinResult="";private int spinBalance,spinSettled;private boolean spinWon,spinPending;private long spinRequested;private boolean colorDragging;
    private final int[] reels={0,0,0};
    private static final String[] SYMBOLS={"7","★","◆","♥","♣","$"};
    public PhoneScreen(PhoneData.Snapshot data){this(data,false);}
    public PhoneScreen(PhoneData.Snapshot data,boolean laptop){this(data,laptop?LaptopDevices.LAPTOP:null);}
    public PhoneScreen(PhoneData.Snapshot data,LaptopDevices.Profile profile){super(PhoneTheme.label(profile==null?"Samsung":profile.label()));this.data=data;UpdateFeed.check(updateTarget,authorEdition,false);this.computer=profile;this.laptop=profile!=null;this.hardware=profile!=null&&!profile.tablet()&&!profile.monitor()?new LaptopHardware(this):null;this.theme=laptop?PhoneTheme.loadComputer(profile):PhoneTheme.load();if(laptop)locked=false;}
    public String computerId(){return computer==null?"":computer.id();}
    private int desktopLeft(){return left-(760-pw)/2-(windowsDesktop()&&laptopRestored&&!app.equals("home")?windowX:0);}
    private int desktopTop(){return top-(desktopHeight()-ph)/2-(windowsDesktop()&&laptopRestored&&!app.equals("home")?windowY:0);}
    private double screenX(double x){return width/2d+(x-380)*phoneScale();}
    private double screenY(double y){return height/2d+(y-desktopCenterY()-hardwareOffset())*phoneScale();}
    void hardwareClick(double x,double y,int button){var e=new net.minecraft.client.input.MouseButtonEvent(screenX(x),screenY(y),new net.minecraft.client.input.MouseButtonInfo(button==0?InputConstants.MOUSE_BUTTON_LEFT:InputConstants.MOUSE_BUTTON_RIGHT,0));mouseClicked(e,false);mouseReleased(e);}
    void hardwareMove(double x,double y){mouseMoved(screenX(x),screenY(y));}
    void hardwareScroll(double x,double y,double horizontal,double vertical){mouseScrolled(screenX(x),screenY(y),horizontal,vertical);}
    private void computerFinish(GuiGraphicsExtractor g){
        if(!laptop)return;
        if(hardware!=null){hardware.cursor(g,desktopLeft(),desktopTop());g.pose().popMatrix();}
        else{float wake=opening();if(closingAt>0)wake=1-PhoneLock.ease((System.currentTimeMillis()-closingAt)/230d);int alpha=Math.clamp((int)((1-wake)*255),0,255);if(alpha>0)PhoneButton.rounded(g,left,top,pw,ph,6,alpha<<24);}
    }
    public boolean isLaptop(){return laptop;}
    private java.util.UUID laptopFrame;
    public void attachLaptopFrame(java.util.UUID id){laptopFrame=id;}
    private boolean framedLaptopAvailable(){
        if(laptopFrame==null||minecraft.level==null||minecraft.player==null)return false;
        for(var entity:minecraft.level.entitiesForRendering()){
            if(!entity.getUUID().equals(laptopFrame)||!(entity instanceof net.minecraft.world.entity.decoration.ItemFrame frame))continue;
            if(!frame.isAlive()||frame.distanceToSqr(minecraft.player)>64)return false;
            if(computer.monitor())return KsepsMonitors.profile(frame.getItem())==computer;
            return LaptopDevices.isLaptop(frame.getItem());
        }
        return false;
    }
    private String contactRequestState="";
    public void accept(PhoneData.Snapshot next){
        String requests=RelayClient.list("contactRequests").toString();boolean requestsChanged=!requests.equals(contactRequestState);contactRequestState=requests;
        int previousCoins=data.coins();
        boolean changed=!data.contacts().equals(next.contacts())||!data.messages().equals(next.messages());
        boolean soundChanged=data.soundMode()!=next.soundMode()||data.ringtone()!=next.ringtone()||data.notification()!=next.notification();
        int oldHeight=font==null?0:chatLayout().height();if(app.equals("max")&&!contact.isEmpty())history.put(contact,messages());data=next;
        if(chatTarget>1&&font!=null){int delta=chatLayout().height()-oldHeight;chatTarget+=delta;chatScroll+=delta;}
        if(next.status().equals("vpn:brick")){if(!theme.bricked){theme.bricked=true;bootAt=System.currentTimeMillis();locked=false;vpnConnecting=false;solitaireDragging=false;goNow("vpn");}return;}
        if(next.status().equals("vpn:retry")){vpnConnecting=false;status("Нет свободных серверов. Попробуйте позже");rebuildWidgets();return;}
        if(!next.status().isEmpty()){
            lootPending=false;
            if(next.status().startsWith("loot:")){String[] parts=next.status().substring(5).split(":",2);lootReward=parts[0];lootModel=parts.length>1?parts[1]:"";lootAt=System.currentTimeMillis();go("loot");}else if(next.spin()==0)status(next.status());
        }
        if(purchase!=null){purchase.active=data.elytraAvailable()&&data.buyerBalance()>=data.elytraPrice();purchase.setMessage(PhoneTheme.label((data.elytraUntil()>System.currentTimeMillis()?"Продлить":"Подключить")+" · "+data.elytraPrice()+" модсов"));}
        if(next.spin()==0&&next.status().equals("Недостаточно монет"))spinPending=false;
        if(next.spin()!=0&&next.spin()!=lastSpin){spinPending=false;spinSettled=next.coins();spinWon=next.status().startsWith("Выигрыш:");spinResult=next.status();spinBalance=previousCoins;status="";lastSpin=next.spin();spinStart=System.currentTimeMillis();reels[0]=next.a();reels[1]=next.b();reels[2]=next.c();}
        if(soundChanged&&app.equals("sounds"))rebuildWidgets();
        if((changed||requestsChanged)&&(app.equals("contactrequests")||app.equals("max")||app.equals("phone")||app.equals("contacts")))rebuildWidgets();
    }
    public void acceptComms(PhoneComms.State next){
        boolean changed=!comms.phase().equals(next.phase())||comms.recording()!=next.recording();
        comms=next;if(next.phase().equals("idle")){PhoneClient.callSpeakerMuted=false;PhoneClient.callMicrophoneMuted=false;}if(!next.status().isEmpty())status(next.status());
        if (changed && handCallOnly && next.phase().equals("idle") && minecraft.gui.screen() == this) {
            onClose();
            return;
        }
        if(!next.phase().equals("idle")) arcadeInput.cancel();
        if(!next.phase().equals("idle")&&worldPhoto!=null){goNow(worldPhotoBack);return;}
        if(changed)rebuildWidgets();
    }
    private void controlsHint(String s){status(s);controlHint=true;statusUntil=System.currentTimeMillis()+12000;}
    private void status(String s){controlHint=false;statusDx=statusDy=0;statusGesture=false;status=s;statusUntil=System.currentTimeMillis()+2400;}
    private void request(String a,String target,String text,int value){PhoneClient.action(this,a,target,text,value);}
    void feedback(String text){status(text);}
    void rebuildPhone(){rebuildWidgets();}
    private record Menu(String app, String contact, String call, String lock) {}
    private Menu widgetMenu;

    private Menu menu() {
        return new Menu(app, contact, comms.phase(), lockVisible() ? lockMode : "");
    }

    private List<AbstractWidget> keyboardWidgets() {
        return children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
                .filter(w -> w.isActive() && w.getWidth() > 0 && w.getHeight() > 0
                        && (!(w instanceof PhoneScrollList list) || list.hasSelectionTarget()))
                .toList();
    }

    @Override protected void rebuildWidgets() {
        var previous = handDisplay && menu().equals(widgetMenu) && getFocused() instanceof AbstractWidget widget
                ? widget : null;
        var listFocus = previous instanceof PhoneScrollList list ? list.keyboardFocus() : null;
        int cursor = previous instanceof EditBox edit ? edit.getCursorPosition() : -1;
        super.rebuildWidgets();
        if (previous == null || !menu().equals(widgetMenu)) return;
        for (var widget : keyboardWidgets()) {
            if (widget.getClass() != previous.getClass() || !widget.getRectangle().equals(previous.getRectangle())) continue;
            setFocused(widget);
            if (widget instanceof PhoneScrollList list) list.restoreKeyboardFocus(listFocus);
            if (widget instanceof EditBox edit) edit.moveCursorTo(cursor, false);
            break;
        }
    }

    private boolean handTab(KeyEvent event) {
        if (!handDisplay || event.key() != InputConstants.KEY_TAB) return false;
        var items = keyboardWidgets();
        if (items.isEmpty()) return true;
        int index = items.indexOf(getFocused());
        int step = event.hasShiftDown() ? -1 : 1;
        var next = items.get(Math.floorMod(index < 0 && step < 0 ? -1 : index + step, items.size()));
        if (next != getFocused()) {
            setFocused(next);
            initializeRowFocus(next, step < 0 ? InputConstants.KEY_UP : InputConstants.KEY_DOWN);
        }
        return true;
    }
    private void initializeRowFocus(AbstractWidget widget, int direction) {
        if (widget == contactNavigation) focusedContact = "";
        if (widget == contactNavigation || widget instanceof PhoneScrollList || widget instanceof PhoneGallery)
            widget.keyPressed(new KeyEvent(direction, direction, 0));
    }

    private boolean menuKey(KeyEvent event) {
        var before = getFocused();
        boolean handled = super.keyPressed(event);
        if (!handDisplay || before == getFocused() || !(getFocused() instanceof AbstractWidget next)) return handled;
        initializeRowFocus(next, event.key() == InputConstants.KEY_UP ? InputConstants.KEY_UP : InputConstants.KEY_DOWN);
        return true;
    }

    void refreshGroup(){if(!contact.isEmpty()&&groupContact())acceptHistory(new PhonePayload.History(contact,List.of(),false,PhoneClient.group(contact)));}
    void refresh(){accept(PhoneClient.snapshot());}

    private PhoneScreenMarkup markup;
    private PhoneButton markupKeyboard;
    private int markupX, markupY;
    private boolean captureRequested, captureReading;

    boolean screenCaptureRequested() { return captureRequested; }

    private void capturePhoneScreen() {
        if (laptop || lockVisible() || !comms.phase().equals("idle") || doomFullscreen
                || app.equals("markup") || captureRequested || captureReading) return;
        captureRequested = true;
    }

    void readScreenCapture(com.mojang.blaze3d.pipeline.RenderTarget frame) {
        captureRequested = false;
        captureReading = true;
        try {
            net.minecraft.client.Screenshot.takeScreenshot(frame, image -> minecraft.execute(() -> {
                captureReading = false;
                if (minecraft.gui.screen() != this || closingAt != 0 || lockVisible()) {
                    image.close();
                    return;
                }
                markup = new PhoneScreenMarkup(minecraft, image);
                markupX = markupY = -1;
                goNow("markup");
            }));
        } catch (RuntimeException error) {
            captureReading = false;
            ClientMod.LOG.warn("Could not capture phone display",error);
            status("Не удалось снять экран");
        }
    }

    private void closeMarkup() {
        if (markup != null) {
            markup.close();
            markup = null;
        }
    }

    private PhoneScreenMarkup.Canvas markupCanvas() {
        return markup.canvas(left + 16, top + 77, pw - 32, Math.max(34, ph - 190));
    }

    private void saveMarkup(boolean share) {
        var current = markup;
        current.save(name -> {
            if (markup != current || minecraft.gui.screen() != this) return;
            if (name == null) {
                status("Не удалось сохранить снимок");
                return;
            }
            selectPhoto(name,"","gallery");
            if(share)shareMedia();
        });
    }

    private void markupWidgets(int x, int w) {
        if (markup == null) return;
        if (handDisplay) {
            var canvas = markupCanvas();
            markupKeyboard = button("Рисование", canvas.x(), canvas.y(), canvas.w(), canvas.h(), () -> {}).hitOnly();
        }
        for (int i = 0; i < PhoneScreenMarkup.COLORS.length; i++) {
            int color = PhoneScreenMarkup.COLORS[i];
            int cell = (w - 20) / 5;
            button("●", x + i * (cell + 5), top + ph - 106, cell, 25,
                    () -> { markup.color(color); rebuildWidgets(); }).secondary(
                    markup.color() == color ? theme.selected() : theme.card(),color);
        }
        int cell = (w - 20) / 5;
        button("↺", x + 4 * (cell + 5), top + ph - 106, cell, 25,
                () -> markup.reset()).secondary(theme.card(),theme.text());
        int half = (w - 8) / 2;
        button("Сохранить",x,top+ph-71,half,30,()->saveMarkup(false));
        button("Поделиться",x+half+8,top+ph-71,half,30,()->saveMarkup(true));
    }

    private boolean markupKey(KeyEvent event, int key) {
        if (markup == null || !handDisplay || !app.equals("markup") || getFocused() != markupKeyboard) return false;
        var canvas = markupCanvas();
        if (markupX < 0 || markupY < 0) {
            markupX = canvas.w() / 2;
            markupY = canvas.h() / 2;
        }
        int dx = (key == 262 ? 1 : 0) - (key == 263 ? 1 : 0);
        int dy = (key == 264 ? 1 : 0) - (key == 265 ? 1 : 0);
        if (event.isConfirmation()) {
            if (markup.drawing()) markup.stopStroke();
            else markup.stroke(canvas, canvas.x() + markupX, canvas.y() + markupY);
            return true;
        }
        if (dx == 0 && dy == 0) {
            if (markup.drawing()) markup.stopStroke();
            return false;
        }
        markupX = Math.clamp(markupX + dx * 3, 0, canvas.w() - 1);
        markupY = Math.clamp(markupY + dy * 3, 0, canvas.h() - 1);
        if (markup.drawing()) markup.stroke(canvas, canvas.x() + markupX, canvas.y() + markupY);
        return true;
    }

    private final PhoneClock clock = PhoneClock.INSTANCE;
    private enum IdeaView { WRITE, LIST, THREAD }
    private IdeaView ideaView = IdeaView.WRITE;
    private final java.util.ArrayDeque<Long> ideaPages = new java.util.ArrayDeque<>();
    private String ideaDraft = "", ideaReplyDraft = "";
    private long ideaTopic, ideaReplyBefore;
    private int acceptedIdea = PhoneIdeas.accepted();
    private int repliedIdea = PhoneIdeas.replied();
    private int ideaRevision = PhoneIdeas.revision();

    void timerEnded() {
        if (app.equals("clock")) rebuildWidgets();
        status("Таймер завершён");
    }

    private void clockWidgets(int x, int y, int w) {
        int step = (w - 12) / 4;
        int[] seconds = {-60, -10, 10, 60};
        String[] labels = {"−1 мин", "−10 с", "+10 с", "+1 мин"};
        for (int i = 0; i < seconds.length; i++) {
            int change = seconds[i];
            var adjust = button(labels[i], x + i * (step + 4), y + 71, step, 26,
                    () -> { clock.adjustTimer(change); rebuildWidgets(); }).secondary(theme.card(), theme.text());
            adjust.active = !clock.timerRunning();
        }
        int half = (w - 8) / 2;
        button(clock.timerRunning() ? "Пауза" : "Старт", x, y + 104, half, 30,
                () -> { clock.toggleTimer(); rebuildWidgets(); });
        button("Сброс", x + half + 8, y + 104, half, 30,
                () -> { clock.resetTimer(); rebuildWidgets(); }).secondary(theme.card(), theme.text());
        button(clock.stopwatchRunning() ? "Пауза" : "Старт", x, y + 220, half, 30,
                () -> { clock.toggleStopwatch(); rebuildWidgets(); });
        button("Сброс", x + half + 8, y + 220, half, 30,
                () -> { clock.resetStopwatch(); rebuildWidgets(); }).secondary(theme.card(), theme.text());
    }

    private void trickWidgets(int y) {
        var rows = new ArrayList<PhoneScrollList.Row>();
        for (var trick : PhoneTricks.Trick.values()) {
            var skill = PhoneTricks.skill(minecraft, trick);
            rows.add(new PhoneScrollList.Row(trick.label + " · " + trick.binding(),
                    "Ур. " + skill.level() + "  ·  " + skill.progress() + "  ·  Удач " + skill.catches() + "/" + skill.attempts(),
                    "", 0, "", false, null, "", null));
        }
        rows.add(new PhoneScrollList.Row("Как выполнить трюк", "В мире нажми клавишу и повтори её в зелёной зоне",
                "", 0, "", false, null, "", null));
        rows.add(new PhoneScrollList.Row("Свободное вращение", "Удерживай " + PhoneTricks.Trick.SPIN.binding(),
                "", 0, "", false, null, "", null));
        scrollList(rows, y, 49);
    }

    private void ideaWidgets(int x, int y, int w) {
        ideaRevision = PhoneIdeas.revision();
        if (acceptedIdea != PhoneIdeas.accepted()) {
            acceptedIdea = PhoneIdeas.accepted();
            ideaDraft = "";
        }
        if (repliedIdea != PhoneIdeas.replied()) {
            repliedIdea = PhoneIdeas.replied();
            ideaReplyDraft = "";
            ideaReplyBefore = 0;
        }
        boolean pending = PhoneIdeas.pending();
        int half = (w - 8) / 2;
        if (ideaView == IdeaView.WRITE) {
            button("Мои идеи", x, y, w, 26, () -> {
                ideaView = IdeaView.LIST;
                ideaPages.clear();
                loadIdeas();
            }).secondary(theme.card(), theme.text()).active = !pending;
            var field = discField(x, y + 43, w, 500, ideaDraft, "Что добавить или изменить?");
            field.setResponder(value -> ideaDraft = value);
            field.setEditable(!pending);
            button("Отправить автору", x, y + 79, w, 30,
                    () -> { PhoneIdeas.send(ideaDraft); rebuildWidgets(); }).active = !pending;
            return;
        }
        if (ideaView == IdeaView.LIST) {
            button("Новая идея", x, y, half, 26, () -> { ideaView = IdeaView.WRITE; rebuildWidgets(); }).active = !pending;
            button("Обновить", x + half + 8, y, half, 26, this::loadIdeas)
                    .secondary(theme.card(), theme.text()).active = !pending;
            var page = PhoneIdeas.page();
            var rows = new ArrayList<PhoneScrollList.Row>();
            for (var topic : page.topics()) {
                rows.add(new PhoneScrollList.Row(topic.body().replace('\n', ' '),
                        topic.room() + " · " + topic.replyCount() + " отв.", "", 0, "", !pending, () -> {
                    ideaView = IdeaView.THREAD;
                    ideaTopic = topic.id();
                    ideaReplyBefore = 0;
                    ideaReplyDraft = "";
                    loadIdeaThread();
                }, "", null));
            }
            if (!rows.isEmpty()) {
                var position = listPositions.computeIfAbsent("ideas", key -> new PhoneScrollList.Position());
                scrollPanel = addRenderableWidget(new PhoneScrollList(x, y + 61, w, top + ph - 63 - y - 61,
                        theme, position, rows, 45));
            }
            button("Назад", x, top + ph - 53, half, 26, () -> { ideaPages.removeLast(); loadIdeas(); })
                    .secondary(theme.card(), theme.text()).active = !pending && !ideaPages.isEmpty();
            button("Дальше", x + half + 8, top + ph - 53, half, 26, () -> {
                ideaPages.addLast(page.nextBefore()); loadIdeas();
            }).secondary(theme.card(), theme.text()).active = !pending && page.nextBefore() != 0;
            return;
        }
        var thread = PhoneIdeas.discussion();
        boolean available = thread != null && thread.topic().id() == ideaTopic;
        button("К списку идей", x, y, half, 26, () -> { ideaView = IdeaView.LIST; loadIdeas(); }).active = !pending;
        button("Обновить", x + half + 8, y, half, 26, () -> { ideaReplyBefore = 0; loadIdeaThread(); })
                .secondary(theme.card(), theme.text()).active = !pending;
        if (!available) return;
        button("Ранние ответы", x, y + 32, w, 24, () -> { ideaReplyBefore = thread.nextBefore(); loadIdeaThread(); })
                .secondary(theme.card(), theme.text()).active = !pending && thread.nextBefore() != 0;
        addRenderableWidget(new PhoneIdeaHistory(x, y + 63, w, top + ph - 92 - y - 63, font, theme, thread));
        var field = discField(x, top + ph - 82, w, 500, ideaReplyDraft, "Ответ…");
        field.setResponder(value -> ideaReplyDraft = value);
        field.setEditable(!pending);
        button("Отправить ответ", x, top + ph - 51, w, 25, () -> {
            PhoneIdeas.reply(ideaTopic, ideaReplyDraft);
            rebuildWidgets();
        }).active = !pending;
    }

    private void loadIdeas() {
        listPositions.remove("ideas");
        PhoneIdeas.list(ideaPages.isEmpty() ? 0 : ideaPages.getLast());
        rebuildWidgets();
    }

    private void loadIdeaThread() {
        PhoneIdeas.open(ideaTopic, ideaReplyBefore);
        rebuildWidgets();
    }

    boolean showClockIsland() {
        return !laptop && !landscape && comms.phase().equals("idle")
                && PhoneClock.hasIsland(theme.device) && !clock.island().isEmpty();
    }

    private void drawClockIsland(GuiGraphicsExtractor graphics) {
        if (!showClockIsland()) return;
        int y = handDisplay ? top + 8 : top + ph / 2 - 213;
        PhoneButton.rounded(graphics, left + pw / 2 - 33, y, 66, 16, 8, 0xff040509);
        PhoneTypography.centered(graphics, font, clock.island(), left + pw / 2, y + 4, 9, 62,
                clock.expired() ? 0xffff8c96 : 0xffffd09d);
    }

    private static final int APP_OPEN_MS = 360, APP_CLOSE_MS = 300;
    private String launchingIcon, zoomIcon;
    private int launchingSlot = -1, zoomSlot = -1;
    private long appZoomAt, appClosingAt;
    private float closeFrom;

    private void go(String next) {
        if (!app.equals("home") && next.equals("home") && (laptop || zoomIcon != null && !landscape)) {
            if (appClosingAt == 0) {
                if (!laptop) {
                    refreshRecentDock(homeApps());
                    if (PhoneLauncherGrid.recent(zoomSlot)) {
                        int index = recentDock.indexOf(zoomIcon);
                        if (index < 0 || !launcherGrid().hasRecentDock()) {
                            goNow(next);
                            return;
                        }
                        zoomSlot = PhoneLauncherGrid.recentSlot(index);
                    }
                }
                long now = System.currentTimeMillis();
                closeFrom = appOpenness(now);
                appClosingAt = now;
            }
            return;
        }
        goNow(next);
    }

    private float appOpenness(long now) {
        if (appClosingAt != 0) {
            float t = Math.clamp((now - appClosingAt) / (float) APP_CLOSE_MS, 0, 1);
            return closeFrom * (1 - t * t * (3 - 2 * t));
        }
        return appZoomAt == 0 ? 1 : PhoneLock.ease((now - appZoomAt) / (double) APP_OPEN_MS);
    }

    private boolean appZoomBlocksPointer() {
        return appClosingAt > 0 || !landscape && zoomIcon != null && !lockVisible()
                && comms.phase().equals("idle") && appOpenness(System.currentTimeMillis()) < .88f;
    }

    private void doomSensitivity(int delta){
        theme.doomSensitivity=Math.clamp(theme.doomSensitivity+delta,25,400);
        theme.save();if(doom!=null)doom.sensitivity(theme.doomSensitivity);
    }
    private void goNow(String next){
        if(!laptop&&next.equals("shop"))next="home";
        if(next.equals(BoardGameRelay.PET_ROOM))next=PocketPet.APP;
        appClosingAt = 0;
        appZoomAt = 0;
        boolean fromLauncher = app.equals("home") && !next.equals("home") && !laptop && !landscape;
        if (next.equals("home")) {
            zoomIcon = null;
            zoomSlot = -1;
        } else if (fromLauncher) {
            if (launchingSlot >= 0 && fromHand && !PhoneLauncherGrid.dock(launchingSlot)) {
                homeGroup = PhoneLauncherGrid.group(launchingSlot);
            }
            var grid = launcherGrid();
            zoomSlot = grid.visible(launchingSlot, grid.view(homeGroup)) ? launchingSlot : -1;
            zoomIcon = zoomSlot == -1 ? null : launchingIcon;
        }
        widgetMenu = null;
        if (fromHand && next.equals("home") && !app.equals("home") && !lockVisible()
                && comms.phase().equals("idle")) {
            onClose();
            return;
        }
        if (!next.equals("markup")) closeMarkup();
        if(!next.equals("camera")&&!next.equals("round"))closeWorldPhoto();
        if(!app.equals(next)){
            arcadeInput.cancel();
            if(app.equals("round"))closeRound();
            if(app.equals("video")){
                if(next.equals("photoshare"))videoView.pause();
                else videoView.close();
            }
            if(app.equals("photoshare")&&mediaShareBack.equals("video")&&!next.equals("video"))videoView.close();
            if(app.equals("facepreview"))cancelCamera();
            if(app.equals("max")){cancelVoice();if(!next.equals("round"))stopAudio();}
        }
        webTextFocus(false);if(browser!=null&&!webApp(next)){browser.detach();browser=null;webMenu=false;}if(doomMouse&&!next.equals("doom"))doomCapture(false);if(app.equals("doom")&&!next.equals("doom")&&doom!=null){doom.close();doom=null;}appAt=System.currentTimeMillis();telegramNotice=false;homeMenu=false;homeGesture=false;draggedHome="";if(app.equals("spychat")&&!next.equals("spychat"))request("spystop","","",0);if(input!=null)draft=input.getValue();input=null;app=next;focusedContact="";if(!canRotate())requestedLandscape=false;if(next.equals("max")&&!contact.isEmpty()){history.remove(contact);historyMore.put(contact,true);historyLoading=false;}page=0;chatScroll=chatTarget=contactScroll=contactTarget=0;contentHits.clear();rebuildWidgets();
        if (fromLauncher && zoomIcon != null) {
            if (scrollPanel instanceof PhoneScrollList list) list.settleScroll();
            appZoomAt = System.currentTimeMillis();
        }
        if(next.equals("max")&&!contact.isEmpty())older();
    }
    private PhoneButton button(String s,int x,int y,int w,int h,Runnable action){return addRenderableWidget(new PhoneButton(s,x,y,w,h,action));}
    private PhoneButton row(String s,int y,Runnable action){return button(s,left+16,y,pw-32,36,action).row(theme.text(),theme.muted());}
    private void applyPhoneStyle(){
        PhoneButton.iconContainerColor=theme.iconContainer();PhoneButton.iconInkColor=theme.iconInk();PhoneButton.device=mi9t()&&PhoneClient.miFirmware()==PhoneClient.MiFirmware.COLOR?"mi_color":theme.device;theme.ensureWidgets();PhoneButton.monochromeIcons=theme.monochrome();PhoneButton.accentColor=theme.accent();PhoneButton.accentTextColor=theme.accentText();PhoneButton.onAccentColor=theme.onAccent();PhoneButton.surfaceColor=theme.surface();
    }

    @Override protected void setInitialFocus() {
        if (arcadeKeyboard != null) setInitialFocus(arcadeKeyboard);
        else super.setInitialFocus();
    }

    @Override protected void init(){
        var currentMenu = menu();
        handFileDraft = handFilePath != null && currentMenu.equals(widgetMenu) ? handFilePath.getValue() : "";
        handFilePath = null;
        widgetMenu = currentMenu;
        arcadeKeyboard = null;
        if(discName!=null)discNameDraft=discName.getValue();if(discUrl!=null)discUrlDraft=discUrl.getValue();discName=null;discUrl=null;
        if(wallpaperPath!=null)wallpaperDraft=wallpaperPath.getValue();wallpaperPath=null;if(groupName!=null)groupDraft=groupName.getValue();groupName=null;
        browserAddress=null;
        if(input!=null)draft=input.getValue();input=null;red=null;green=null;blue=null;purchase=null;scrollPanel=null;numberField=null;dialButton=null;contactNavigation=null;
        if(minecraft.player!=null)theme.device=laptop?computer.skin():mi9t()?PhoneClient.miFirmware().style:PhoneClient.device();
        PhoneFold foldProfile=laptop?null:PhoneFold.of(PhoneClient.device());
        if(foldProfile!=foldable){foldable=foldProfile;handsetUnfolded=fromHand?PhoneHandMode.unfolded():foldProfile==PhoneFold.FLIP;hingeAt=0;}
        boolean movingFlip = foldable==PhoneFold.FLIP && (flipClosing() || hingeMoving());
        boolean nextLandscape = movingFlip ? landscape
            : !lockVisible()&&comms.phase().equals("idle")&&canRotate()&&requestedLandscape;
        if(nextLandscape!=landscape){rotationFrom=phoneAngle();rotationTo=nextLandscape?(float)Math.PI/2:0;rotationAt=System.currentTimeMillis();landscape=nextLandscape;}
        ph=windowsDesktop()&&laptopRestored&&!app.equals("home")?360:laptop?desktopHeight():landscape?236:440;pw=laptop?(windowsDesktop()&&laptopRestored&&!app.equals("home")?640:760):landscape?440:236;
        if (melonPhone()) {
            if (landscape) ph = melonScreenWidth();
            else pw = melonScreenWidth();
        }
        // Reserve enough space for the rotating corners, in either orientation.
        uiScale=laptop?phoneScale():Math.min(1f,Math.min((height-12)/440f,(width-12)/236f));
        if(foldable!=null&&!landscape){
            boolean innerLayout=handsetUnfolded || foldable==PhoneFold.DUO&&hingeAt!=0;
            pw=innerLayout?foldable.openWidth:foldable.closedWidth;
        }
        if (handDisplay && !landscape) {
            var model = PhoneClient.device();
            float aspect = com.createfly.vaporworks.clientonly.CallHandsetVisual.displayAspect(model, handsetUnfolded);
            pw = Math.max(236, Math.round(ph * aspect));
            ph = Math.round(pw / aspect);
        }
        applyPhoneStyle();
        left=Math.round((width/uiScale-pw)/2);top=Math.round((height/uiScale-ph)/2);
        if(windowsDesktop()&&laptopRestored&&!app.equals("home")){left+=windowX;top+=windowY;}
        if(doomFullscreen&&app.equals("doom")){if(doomOverlay)doomWidgets(8,4,Math.min(300,width-16));return;}
        if(browser!=null&&webApp(app)){
            float targetScale=melonPhone()?phoneScale():landscape?Math.min((width-24)/456f,(height-24)/252f):uiScale;
            webPixelScale=Math.clamp((int)Math.ceil(targetScale*minecraft.getWindow().getWidth()/minecraft.getWindow().getGuiScaledWidth()),3,8);
            browser.resize(webWidth()*webPixelScale,webHeight()*webPixelScale,webPixelScale);
        }
        if(windowsDesktop())desktopChromeWidgets();else if(laptop){button("Домой",left+pw/2-28,top+ph-20,56,18,()->goNow("home")).hitOnly();button("Закрыть планшет",left+pw-26,top+1,25,24,this::onClose).hitOnly();}
        if(theme.bricked&&!laptop)return;
        if(lockVisible()){lockWidgets();return;}
        if(app.equals("doom")&&!laptop)button("↔",left+pw-43,top+36,24,20,this::toggleOrientation).transparent();
        if(!laptop&&!(handDisplay&&homeMenu))button("Домой",left+pw/2-32,top+ph-19,64,18,()->{contact="";go("home");}).hitOnly();
        if(comms.phase().equals("idle")&&!app.equals("home")&&!webApp(app))button("",left+12,top+40,22,24,this::back).backIcon();
        int x=left+16,y=top+77,w=pw-32;
        if(!comms.phase().equals("idle")){
            button("Свернуть",left+pw-80,top+38,66,24,PhoneCallView::minimize).secondary(theme.surface(),theme.text());
            if(comms.phase().equals("incoming")){
                if(VoiceBridgeCalls.video())button("Принять с видео",left+pw/2-70,top+ph-143,140,28,()->request("accept","","",1));
                button(VoiceBridgeCalls.video()?"Принять только звук":"Принять вызов",left+pw/2-70,top+ph-105,52,52,()->request("accept","","",0)).glyph("call",0xff35b96e);
                button("Отклонить вызов",left+pw/2+18,top+ph-105,52,52,()->request("hangup","","",0)).glyph("hangup",0xffea5067);
            }else{
                if(comms.phase().equals("active")){
                    button("Микрофон",left+pw/2-76,top+ph-166,48,48,()->{
                        PhoneClient.callMicrophoneMuted=!PhoneClient.callMicrophoneMuted;
                        PhoneClient.capture=!PhoneClient.callMicrophoneMuted;
                        callAudio();rebuildWidgets();
                    }).glyph(PhoneClient.callMicrophoneMuted?"mic_off":"mic",PhoneClient.callMicrophoneMuted?0xffea5067:theme.surface());
                    button("Звук собеседника",left+pw/2+28,top+ph-166,48,48,()->{
                        PhoneClient.callSpeakerMuted=!PhoneClient.callSpeakerMuted;callAudio();rebuildWidgets();
                    }).glyph(PhoneClient.callSpeakerMuted?"speaker_off":"speaker",PhoneClient.callSpeakerMuted?0xffea5067:theme.surface());
                    if(VoiceBridgeCalls.canToggleCamera()){
                        button(VoiceBridgeCalls.localCamera()?"Выкл.":"Вкл.",left+pw/2-23,top+ph-155,46,26,()->{
                            VoiceBridgeCalls.toggleCamera();rebuildWidgets();
                        }).secondary(theme.surface(),theme.text());
                    }
                }
                button("Завершить вызов",left+pw/2-26,top+ph-86,52,52,()->request("hangup","","",0)).glyph("hangup",0xffea5067);
            }
            return;
        }
        switch(app){
            case "callmode" -> {
                button("Аудиозвонок",x,y+40,w,33,()->startContactCall(false));
                button("Видеозвонок",x,y+83,w,33,()->startContactCall(true));
            }
            case "camera" -> {
                if(worldPhoto==null)break;
                int middle=left+pw/2, bottom=top+ph;
                int shutterWidth=Math.min(pw-24,214);
                cameraShutter=button(cameraShutterLabel(),middle-shutterWidth/2,bottom-66,shutterWidth,40,worldPhoto::take);
                cameraShutter.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                        Component.literal(handDisplay ? "Съёмка · Enter" : "Съёмка · пробел")));
                for (boolean video : new boolean[]{false,true}) {
                    int fill=video==worldPhoto.videoMode()?theme.accent():theme.surface();
                    button(video?"Видео":"Фото",middle+(video?3:-63),bottom-94,60,22,()->{
                        worldPhoto.videoMode(video);rebuildWidgets();
                    }).secondary(fill,video==worldPhoto.videoMode()?0xffffffff:theme.text());
                }
                button(worldPhoto.selfie()?"Основная камера":"Селфи",middle+51,bottom-127,29,25,()->{
                    worldPhoto.flip();rebuildWidgets();
                }).glyph("rotate",theme.surface());
                button("Сетка",left+25,top+62,43,22,()->photoGrid=!photoGrid).secondary(theme.surface(),theme.text());
                button(PhoneWallMount.lightOn()?"Свет вкл":"Фонарик",middle-31,top+62,62,22,()->{
                    PhoneWallMount.toggleLight();rebuildWidgets();
                }).secondary(PhoneWallMount.lightOn()?theme.accent():theme.surface(),theme.text());
                button(worldPhoto.ratio(),left+pw-67,top+62,42,22,()->{
                    worldPhoto.toggleRatio();rebuildWidgets();
                }).secondary(theme.surface(),theme.text());
                for(var zoom:PhoneCameraCapture.Zoom.values()){
                    int fill=worldPhoto.zoom()==zoom?theme.accent():theme.surface();
                    int text=worldPhoto.zoom()==zoom?0xffffffff:theme.text();
                    button(zoom.label,middle-81+zoom.ordinal()*44,bottom-127,42,25,()->{
                        worldPhoto.zoom(zoom);rebuildWidgets();
                    }).secondary(fill,text);
                }
            }
            case "round" -> {
                if(roundView.ready())button("Воспроизвести",x,top+ph-143,w,29,this::replayRound);
                if(!roundRecipient.isEmpty()&&worldPhoto!=null){
                    if(worldPhoto.recordingRound())button("Отменить запись",x,top+ph-99,w,32,()->{worldPhoto.cancelRound();rebuildWidgets();});
                    else{
                        button(worldPhoto.selfie()?"Основная камера":"Селфи",left+pw-48,top+35,28,26,()->{
                            worldPhoto.flip();rebuildWidgets();
                        }).glyph("rotate",theme.surface());
                        button(roundDraft==null?"Записать кружок":"Перезаписать",x,top+ph-101,w,29,this::recordRound).active=!roundUploading;
                        if(roundDraft!=null)button(roundUploading?"Отправка…":"Отправить кружок",x,top+ph-62,w,29,this::sendRound).active=!roundUploading;
                    }
                }
            }
            case "home" -> {if(windowsDesktop())desktopWidgets();else if(laptop)tabletWidgets();else homeWidgets();}
            case "solitaire","durak" -> cardsWidgets();
            case "four" -> fourWidgets(x,y,w);
            case BoardGameRelay.TIC_TAC_TOE, BoardGameRelay.BATTLESHIP, BoardGameRelay.CHESS, BoardGameRelay.COLOR_CARDS, BoardGameRelay.COURIER_RACE, BoardGameRelay.PET_ROOM -> tableWidgets(x,y,w);
            case PocketPet.APP -> petWidgets(x,w);
            case "navigator","navstation","navroute" -> {if(app.equals("navigator")&&railwayApp!=null)railwayApp.widgets();else navigationWidgets();}
            case "market" -> marketWidgets(x, y, w);
            case "browser" -> {
                button("",left+13,top+34,24,26,()->browser.back()).toolbar("chevron");
                browserAddress=discField(left+42,top+41,pw-84,4000,browser.homePage()?"":browser.url(),"Поиск или адрес");
                button("",left+pw-36,top+34,24,26,this::toggleWebMenu).toolbar("more");
                if(browser.homePage()){
                    setFocused(browserAddress);browserAddress.setFocused(true);webFocus=false;
                    button("Найти",x,top+157,w,28,this::browserNavigate);
                    String[] labels={"Google","YouTube","NeftGames"},urls={"https://www.google.com","https://m.youtube.com","https://neft.games"};
                    for(int i=0;i<labels.length;i++){final String url=urls[i];button(labels[i],x,top+205+i*35,w,29,()->{browser.navigate(url);rebuildWidgets();}).secondary(theme.card(),theme.text());}
                }
                if(webMenu)webMenuWidgets();
            }
            case "neftgames","youtube","tiktok","twitch","kick" -> {
                button("",left+13,top+34,24,26,this::back).toolbar("chevron");
                button("",left+pw-36,top+34,24,26,this::toggleWebMenu).toolbar("more");
                if(webMenu)webMenuWidgets();
            }
            case "doom" -> {
                doomWidgets(x,top+ph-82,Math.min(w,280));
            }
            case "loot" -> {
                if(laptop)button("В магазин",x,top+ph-62,w,30,()->go("shop"));
                else button("Домой",x,top+ph-62,w,30,()->go("home"));
            }
            case "game_blockblast","game_tetris","game_snake","game_mines","game_2048","game_sudoku","game_dino","game_bird","game_bubbles","game_courier" -> {
                if(game==null){go("home");return;}
                gameDialogState=game.over?2:game.paused?1:0;
                if(gameDialogState!=0){
                    int dialogY=top+165;
                    button(game.over?(race==null?"Играть снова":"Результаты"):"Продолжить",left+pw/2-76,dialogY+62,152,28,()->{
                        if(game.over)restartGame();
                        else {game.paused=false;rebuildWidgets();}
                    });
                    button("На главный экран",left+pw/2-76,dialogY+96,152,26,()->go("home"));
                    break;
                }
                if (handDisplay) arcadeKeyboard = button("Игровое поле", left + (pw - 200) / 2, top + 100,
                        200, 228, () -> {}).hitOnly();
                if (game.kind == PhoneGame.Kind.ORB_BURST) {
                    button(orbOrbit ? "Вращение" : "Прицел", x, top+ph-52, (w-6)/2, 29, () -> {
                        arcadeInput.cancel();
                        orbOrbit = !orbOrbit;
                        rebuildWidgets();
                    });
                    button("Пауза", x+(w+6)/2, top+ph-52, (w-6)/2, 29, () -> {
                        arcadeInput.cancel();
                        game.paused = true;
                        rebuildWidgets();
                    });
                    break;
                }
                if(game.kind==PhoneGame.Kind.SUDOKU)for(int n=1;n<=9;n++){final int digit=n;button(""+n,left+18+(n-1)*22,top+342,20,27,()->game.key(48+digit)).secondary(theme.card(),theme.text());}
                if(handDisplay||game.kind==PhoneGame.Kind.TETRIS||game.kind==PhoneGame.Kind.SNAKE||game.kind==PhoneGame.Kind.DINO
                        ||game.kind==PhoneGame.Kind.BIRD||game.kind==PhoneGame.Kind.COURIER){
                if (handDisplay && game.kind == PhoneGame.Kind.MINES) {
                    button(gameFlagTool ? "Флаг" : "Открыть", x, top+ph-45, 96, 23, () -> {
                        gameFlagTool = !gameFlagTool;
                        rebuildWidgets();
                    });
                } else if (handDisplay && game.kind == PhoneGame.Kind.BLOCK) {
                    button("Следующая фигура", x, top+ph-45, 96, 23, () -> selectGamePiece(1));
                } else if (handDisplay && game.kind == PhoneGame.Kind.SUDOKU) {
                    button("Стереть", x, top+ph-45, 96, 23, () -> game.key(48));
                } else {
                    button("Управление", x, top+ph-45, 96, 23, () -> controlsHint(arcadeControls()));
                }
                button("Пауза",x+102,top+ph-45,102,23,()->{game.paused=true;rebuildWidgets();});
                }
            }
            case "telegram" -> {button("Попробовать VPN",x,top+ph-78,w,30,()->{if(telegramNotice)launchApp("vpn");}).active=telegramNotice;}
            case "vpn" -> {
                if(vpnConnecting)button("",x,y+140,w,132,()->launchApp(vpnMaxBanner()?"max":"casino")).transparent();
                button(vpnConnecting?"Остановить":"Подключить бесплатно",x,top+ph-78,w,30,()->{
                    vpnConnecting=!vpnConnecting;vpnStartedTick=ticks;vpnRolled=false;rebuildWidgets();
                });
            }
            case "spyowners","spychats" -> contactList();
            case "spychat" -> {}
            case "discs" -> {
                button("+",left+pw-45,top+40,28,26,()->{discFile=null;discNameDraft="";musicImportStatus="";go("discwrite");});
                var rows=new ArrayList<PhoneScrollList.Row>();try{for(var track:MusicLibrary.local().tracks())rows.add(new PhoneScrollList.Row(track.title(),track.file().endsWith(".mp3")?"MP3":"WAV","music",theme.accent(),"Выбрать",true,()->{BoomboxAudio.load(MusicLibrary.local().file(track),track.title());go("music");},"Изменить",()->{editingTrack=track;discNameDraft=track.title();go("musicedit");}));}catch(Exception e){status(e.getMessage());}
                scrollList(rows,y+24,96);
            }
            case "musicedit" -> {
                discName=discField(x,y+24,w,80,discNameDraft,"Название трека");
                button("Сохранить название",x,y+70,w,28,()->{try{MusicLibrary.local().rename(editingTrack.id(),discName.getValue());if(BoomboxAudio.title.equals(editingTrack.title()))BoomboxAudio.title=discName.getValue().strip();go("discs");}catch(Exception e){status(e.getMessage());}});
                button("Выше",x,y+110,(w-6)/2,28,()->{try{MusicLibrary.local().move(editingTrack.id(),-1);status("Трек перемещён выше");}catch(Exception e){status(e.getMessage());}});
                button("Ниже",x+(w+6)/2,y+110,(w-6)/2,28,()->{try{MusicLibrary.local().move(editingTrack.id(),1);status("Трек перемещён ниже");}catch(Exception e){status(e.getMessage());}});
                button("Удалить трек",x,y+150,w,28,()->{try{MusicLibrary.local().remove(editingTrack.id());go("discs");}catch(Exception e){status(e.getMessage());}});
            }
            case "discwrite" -> {
                discFileMode=true;
                discName=discField(x,y+54,w,64,discNameDraft,"Исполнитель - Название");
                button("Проверить текст песни",x,y+190,w,24,()->{discLyricsName=discName.getValue();discLyricsCheck();});
                if (handDisplay) handFileWidgets(x, y+108, w, "Путь к MP3 / WAV", this::selectAudio).active = !musicImporting;
                else button(discFile==null?"Выбрать MP3 / WAV…":"Выбрать другой файл…",x,y+108,w,28,this::chooseAudio).active=!musicImporting;
                button(musicImporting?"Добавление…":"Добавить в библиотеку",x,top+ph-65,w,28,this::addMusic).active=!musicImporting&&discFile!=null;
            }
            case "callstandard" -> {
                var rows=new ArrayList<PhoneScrollList.Row>();
                for(String engine:CallCompatibility.engines())rows.add(new PhoneScrollList.Row(CallCompatibility.label(engine),CallCompatibility.selected().equals(engine)?"Выбрано":"Система звонков","",0,"Выбрать",true,()->{CallCompatibility.select(engine);rebuildWidgets();},"",null));
                rows.add(new PhoneScrollList.Row("Группа TurboMobile",CallCompatibility.groupLabel("builtin"),"",0,"Изменить",true,()->{CallCompatibility.cycleGroup("builtin");rebuildWidgets();},"",null));
                if(CallCompatibility.engines().contains("fox")){
                    rows.add(new PhoneScrollList.Row("Группа Fox Mobile",CallCompatibility.groupLabel("fox"),"",0,"Изменить",true,()->{CallCompatibility.cycleGroup("fox");rebuildWidgets();},"",null));
                    rows.add(new PhoneScrollList.Row("Пароль Fox Mobile",CallCompatibility.foxPassword()?"Защита включена":"Без пароля","",0,"Изменить",true,()->{CallCompatibility.toggleFoxPassword();rebuildWidgets();},"",null));
                }
                scrollList(rows,y,64);
            }
            case "numbers" -> numberWidgets(x,y,w);
            case "organization" -> organizationWidgets(x,y,w);
            case "foxcalls" -> {
                button("Система звонков",x,y,w,28,()->go("callstandard")).secondary(theme.card(),theme.text());
                var rows=new ArrayList<PhoneScrollList.Row>();
                if(minecraft.getConnection()!=null)for(var player:minecraft.getConnection().getOnlinePlayers()){
                    var profile=player.getProfile();if(minecraft.player!=null&&profile.id().equals(minecraft.player.getUUID()))continue;
                    rows.add(new PhoneScrollList.Row(profile.name(),"Simple Voice Chat · Fox Mobile","",0,"Позвонить",true,()->VoiceBridgeCalls.call("svc:"+profile.id()),"",null));
                }
                scrollList(rows,y+42,64);
            }
            case "updates" -> {
                var rows=new ArrayList<PhoneScrollList.Row>();if(Distribution.CURSEFORGE)rows.add(new PhoneScrollList.Row("Файлы на CurseForge",handDisplay?"Скопировать ссылку":"Открыть страницу в системном браузере","",0,"",true,()->openUpdateDownload(Distribution.DOWNLOAD_PAGE),"",null));var feed=UpdateFeed.state;var newer=UpdateFeed.available(installedVersion);
                rows.add(new PhoneScrollList.Row("Установлена "+installedVersion.split("-",2)[0],(authorEdition?"Авторская":"Обычная")+" · Minecraft "+updateTarget,"",0,"",true,()->{},"",null));
                String message=feed.checking()?"Проверяем обновления…":!feed.error().isEmpty()?feed.error():newer!=null?"Доступна версия "+newer.version():feed.releases().isEmpty()?"Нажми, чтобы проверить":"Установлена актуальная версия";
                rows.add(new PhoneScrollList.Row(message,"Нажми для повторной проверки","",0,"",!feed.checking(),()->UpdateFeed.manual(updateTarget,authorEdition),"",null));
                if(newer!=null)rows.add(new PhoneScrollList.Row((handDisplay?"Ссылка на ":"Скачать ")+newer.version(),"Замени JAR после закрытия игры","",0,"",true,()->openUpdateDownload(newer.download()),"",null));
                for(var release:feed.releases())rows.add(new PhoneScrollList.Row("Что нового в "+release.version(),release.date()+" · открыть изменения","",0,"",true,()->{selectedRelease=release;go("changelog");},"",null));
                scrollList(rows,y,64);
            }
            case "changelog" -> {
                var rows=new ArrayList<PhoneScrollList.Row>();
                if(selectedRelease!=null){
                    rows.add(new PhoneScrollList.Row("TurboMobile "+selectedRelease.version(),selectedRelease.date(),"",0,"",true,()->{},"",null));
                    for(String change:selectedRelease.changes()){
                        String rest="• "+change;
                        while(!rest.isEmpty()){
                            String line=font.plainSubstrByWidth(rest,Math.max(60,w-32));if(line.isEmpty())break;
                            rows.add(new PhoneScrollList.Row(line,"","",0,"",true,()->{},"",null));rest=rest.substring(line.length()).stripLeading();
                        }
                    }
                }
                scrollList(rows,y,38);
            }
            case "relaysettings" -> {
                if(Distribution.CURSEFORGE){
                    button("Разрешить передачу данных MAX",x,y+180,w,28,()->{RelayClient.useDefault();rebuildWidgets();});
                    button("Отключить MAX",x,y+218,w,28,()->{RelayClient.configure("");rebuildWidgets();}).secondary(theme.card(),theme.text());
                    break;
                }
                if(relayAddressDraft==null)relayAddressDraft=RelayClient.endpoint.equals(RelayClient.DEFAULT_ENDPOINT)?"":RelayClient.endpoint;
                if(relayBackupDraft==null)relayBackupDraft=RelayClient.backupAddress();
                var address=discField(x,y+23,w,256,relayAddressDraft,"Сервис по умолчанию");address.setResponder(value->relayAddressDraft=value);
                var backup=discField(x,y+72,w,256,relayBackupDraft,"Автоматически для MAX");backup.setResponder(value->relayBackupDraft=value);
                button("Сохранить",x,y+110,w,28,()->{
                    String primary=address.getValue().isBlank()?RelayClient.DEFAULT_ENDPOINT:address.getValue();
                    RelayClient.configure(primary,backup.getValue());rebuildWidgets();
                });
                button("По умолчанию",x,y+146,w,28,()->{RelayClient.useDefault();relayAddressDraft=relayBackupDraft="";rebuildWidgets();}).secondary(theme.card(),theme.text());
                button("Отключить",x,y+182,w,28,()->{RelayClient.configure("");relayAddressDraft="";rebuildWidgets();}).secondary(theme.card(),theme.text());
                button("Скопировать ID",x,y+218,w,28,()->minecraft.keyboardHandler.setClipboard(RelayClient.account)).secondary(theme.card(),theme.text());
            }
            case "markup" -> markupWidgets(x,w);
            case "clock" -> clockWidgets(x,y,w);
            case "tricks" -> trickWidgets(y);
            case "ideas" -> ideaWidgets(x,y,w);
            case "settings" -> {
                y=top+PhoneStyle.settingsY(theme.device);
                
                var sliders=new ArrayList<net.minecraft.client.gui.components.AbstractWidget>();
                sliders.add(new PhoneEffectSlider(left+16,y,pw-32,theme));
                var rows=new ArrayList<PhoneScrollList.Row>();
                rows.add(new PhoneScrollList.Row(UpdateFeed.available(installedVersion)==null?"Обновления":"Доступно обновление · "+UpdateFeed.available(installedVersion).version(),"TurboMobile · "+installedVersion.split("-",2)[0],"",0,"",true,()->go("updates"),"",null));
                rows.add(new PhoneScrollList.Row("Телефон по умолчанию",PhoneClient.preferFox()?"Fox Mobile":"TurboMobile","",0,"",true,()->{PhoneClient.preferFox(!PhoneClient.preferFox());rebuildWidgets();},"",null));
                rows.add(new PhoneScrollList.Row("Сервис MAX","Адрес сервиса и подключение","",0,"",true,()->go("relaysettings"),"",null));
                rows.add(new PhoneScrollList.Row("Мой значок в Tab",ModRoster.share()?"Показывается":"Скрыт","",0,"",true,
                        ()->{if(!ModRoster.toggleShare())status("Не удалось сохранить настройку");rebuildWidgets();},"",null));
                rows.add(new PhoneScrollList.Row("Значки других в Tab",ModRoster.showOthers()?"Показываются":"Скрыты","",0,"",true,
                        ()->{if(!ModRoster.toggleShowOthers())status("Не удалось сохранить настройку");rebuildWidgets();},"",null));
                rows.add(new PhoneScrollList.Row("Экран · "+(theme.dark?"Тёмный":"Светлый"),"","",0,"",true,()->{theme.dark=!theme.dark;theme.save();rebuildWidgets();},"",null));
                for(String[] item:new String[][]{{"Главный экран и иконки","appearance"},{"Цвет интерфейса","accent"},{"Звуки и вибрация","sounds"},{"Цвет корпуса","style"},{"Экран блокировки","security"},{"Об устройстве","about"}})
                    rows.add(new PhoneScrollList.Row(item[0],"","",0,"",true,()->go(item[1]),"",null));
                if (!laptop) rows.add(new PhoneScrollList.Row("Трюки", "Подброс, спиннер и уровни навыков", "", 0, "",
                        true, () -> go("tricks"), "", null));
                if (mi9t()) rows.add(new PhoneScrollList.Row("Прошивка", systemName(), "", 0, "",
                        true, () -> go("firmware"), "", null));
                boolean bb=true;
                if(bb)sliders.add(new PhoneEffectSlider(left+16,y+68,pw-32,theme,true));
                scrollList(rows,y,55);((PhoneScrollList)scrollPanel).headers(sliders);
            }
            case "firmware" -> {
                var rows = new ArrayList<PhoneScrollList.Row>();
                for (var firmware : PhoneClient.MiFirmware.values()) {
                    String selected = firmware == PhoneClient.miFirmware() ? "Установлена" : "";
                    rows.add(new PhoneScrollList.Row(firmware.label, selected, "", 0, "",
                            mi9t(), () -> { PhoneClient.miFirmware(firmware); rebuildWidgets(); }, "", null));
                }
                scrollList(rows, y, 50);
            }
            case "appearance" -> {
                var rows=new ArrayList<PhoneScrollList.Row>();
                rows.add(new PhoneScrollList.Row("Монохромные иконки",theme.monochrome()?"Включены · цвет темы":"Выключены · цветные","",0,"",true,()->{theme.monochromeIcons=!theme.monochrome();theme.save();rebuildWidgets();},"",null));
                rows.add(new PhoneScrollList.Row("Обои","Выбрать изображение","",0,"",true,()->{wallpaperFromHome=false;go("wallpapers");},"",null));
                scrollList(rows,y,55);
            }
            case "widgets" -> {
                var rows=new ArrayList<PhoneScrollList.Row>();
                rows.add(new PhoneScrollList.Row("Добавить часы","Удерживай виджет для переноса","",0,"",true,()->addHomeWidget("clock"),"",null));
                rows.add(new PhoneScrollList.Row("Добавить погоду","Можно разместить несколько","",0,"",true,()->addHomeWidget("weather"),"",null));
                rows.add(new PhoneScrollList.Row("Добавить календарь","Перенос на страницу: удерживай у края","",0,"",true,()->addHomeWidget("calendar"),"",null));
                for(var v:List.copyOf(theme.homeWidgets)){String title=switch(v.kind){case "markup"->"Снимок экрана";case "clock"->"Часы";case "weather"->"Погода";default->"Календарь";};rows.add(new PhoneScrollList.Row(title+" · стр. "+(v.page+1),"Нажми, чтобы удалить виджет","",0,"",true,()->{theme.homeWidgets.remove(v);theme.homePages=launcherPages();theme.save();rebuildWidgets();},"",null));}
                scrollList(rows,y,55);
            }
            case "accent" -> {
                button("Подбирать под обои",x,y,w,40,()->{theme.wallpaperAccent=!theme.wallpaperAccent;theme.save();rebuildWidgets();}).row(theme.text(),theme.muted()).toggle(theme.wallpaperAccent);
                int color=theme.accentColor;
                red=rgb(x,y+224,color>>16&255,"R");green=rgb(x+w/3,y+224,color>>8&255,"G");blue=rgb(x+2*w/3,y+224,color&255,"B");
                button("Применить свой цвет",x,y+283,w,32,()->{int c=selectedColor();if(c<0){status("Значения RGB: от 0 до 255");return;}theme.accentColor=c;theme.wallpaperAccent=false;theme.save();rebuildWidgets();});
            }
            case "strapcolor" -> {
                int color=PhoneClient.strapColor();
                red=rgb(x,y+224,color>>16&255,"R");green=rgb(x+w/3,y+224,color>>8&255,"G");blue=rgb(x+2*w/3,y+224,color&255,"B");
                button("Применить цвет ремня",x,y+283,w,32,()->{int c=selectedColor();if(c<0){status("Значения RGB: от 0 до 255");return;}request("boomboxcontrol","strapcolor","",c);});
            }
            case "security" -> {
                button(theme.pinHash.isEmpty()?"Установить PIN":"Изменить PIN",x,y,w,42,()->{settingPin=true;pinDraft="";go("pinsetup");}).row(theme.text(),theme.muted());
                boolean face=PhoneStyle.hasFaceId(theme.device);
                if(face)button("Face ID",x,y+54,w,44,this::openFacePreview).row(theme.text(),theme.muted());
                else if(!theme.pinHash.isEmpty()){
                    button("Отпечаток",x,y+54,w,44,()->{
                        theme.bindOwner();
                        theme.fingerprintEnabled=!theme.fingerprint();
                        theme.save();rebuildWidgets();
                    }).row(theme.text(),theme.muted()).toggle(theme.fingerprint());
                }
                if(!theme.pinHash.isEmpty()){
                    button("Убрать PIN",x,y+110,w,36,()->{
                        theme.pinHash="";theme.fingerprintEnabled=false;theme.save();rebuildWidgets();
                    }).row(theme.text(),theme.muted());
                }
                button("Заблокировать сейчас",x,y+182,w,32,()->{
                    cancelCamera();if(fromHand)PhoneHandMode.clearUnlock();locked=true;lockMode="lock";lockHint="";rebuildWidgets();
                });
            }
            case "facepreview" -> {
                if(faceScanAt==0)button(theme.facePreviewRegistered?"Повторить настройку":"Начать сканирование",x,top+ph-112,w,32,this::simulateFaceRegistration);
                button("Готово",x,top+ph-72,w,32,()->goNow("security"));
            }
            case "pinsetup" -> pinPad(true);
            case "wallpapers" -> {
                button("‹",x,y,30,28,()->{theme.customWallpaper="";theme.wallpaper=Math.floorMod(theme.wallpaper-1,PhoneWallpapers.COUNT);theme.save();rebuildWidgets();}).transparent();
                button("›",x+w-30,y,30,28,()->{theme.customWallpaper="";theme.wallpaper=(theme.wallpaper+1)%PhoneWallpapers.COUNT;theme.save();rebuildWidgets();}).transparent();
                if (!handDisplay) button("Выбрать файл…",x,y+154,w,28,this::chooseWallpaper);
                wallpaperPath=discField(x,y+219,w,1024,wallpaperDraft,"Путь к PNG / JPG");
                button("Загрузить по пути",x,y+250,w,28,()->{try{importWallpaper(java.nio.file.Path.of(wallpaperPath.getValue().strip()));}catch(Exception e){status("Некорректный путь");}});
                var custom=PhoneWallpapers.files();if(!custom.isEmpty())button("Мои обои · "+custom.size(),x,y+288,w,28,()->{int i=custom.indexOf(theme.customWallpaper);theme.customWallpaper=custom.get((i+1)%custom.size());theme.save();rebuildWidgets();}).transparent();
            }
            case "groupcreate" -> {
                groupName=discField(x,y,w,40,groupDraft,creatingChannel?"Название канала":"Название группы");
                button("Создать · "+selectedMembers.size(),x,top+ph-65,w,28,()->{if(groupName.getValue().isBlank()||(!creatingChannel&&selectedMembers.isEmpty())){status("Введите название и выберите участников");return;}request(creatingChannel?"channelcreate":"groupcreate",String.join(",",selectedMembers),groupName.getValue(),0);groupDraft="";selectedMembers.clear();go("max");});
                contactList();
            }
            case "groupinfo" -> {
                channelMembers();
                var group=groups.get(contact);
                button(group!=null&&group.channel()?"Покинуть канал":"Выйти из группы",x,top+ph-65,w,28,()->{request("groupleave",contact,"",0);contact="";go("max");}).active=group==null||!group.channel()||!group.owner().equals(data.self())||group.members().size()==1;}
            case "sounds" -> {
                row("Режим · "+PhoneAlerts.MODES[data.soundMode()],y,()->request("soundmode","","",(data.soundMode()+1)%3));
                row("Рингтон · "+PhoneClient.ringtoneTitle(),y+40,()->request("ringtone","","",(data.ringtone()+1)%3));
                row("Уведомления · "+PhoneAlerts.NOTIFICATIONS[data.notification()],y+80,()->request("notification","","",(data.notification()+1)%3));
                button("Прослушать звонок",x,y+122,w,28,()->request("previewring","","",0));
                button("Прослушать уведомление",x,y+158,w,28,()->request("previewnotify","","",0));
                if (handDisplay) handFileWidgets(x, y+194, w, "Путь к MP3 / WAV", path -> PhoneClient.importRingtone(path, this));
                else button("Рингтон из MP3 / WAV…",x,y+194,w,28,()->chooseAudio(true));
            }
            case "shop" -> {var rows=new ArrayList<PhoneScrollList.Row>();
                for(String name:List.of("Ноутбук","Laptop","Старый ноутбук","Old Laptop"))rows.add(new PhoneScrollList.Row(name,"Железный слиток · TurboMobile","phone",theme.accent(),"Имя",true,()->{minecraft.keyboardHandler.setClipboard(name);status("Имя скопировано: "+name);},"",null));
                for(var profile:LaptopDevices.profiles())if(profile.tablet()){String rename="Планшет "+profile.brand()+" "+(profile.android()?"Android":"Windows");rows.add(new PhoneScrollList.Row(profile.label(),"Железный слиток · планшет","phone",0xff000000|profile.color(),"Имя",true,()->{minecraft.keyboardHandler.setClipboard(rename);status("Имя скопировано: "+rename);},"",null));}
                for(var model:Catalog.MODELS)if(model.kind().equals("phone")||model.kind().equals("boombox"))rows.add(new PhoneScrollList.Row(model.label(),"Нужен железный слиток","phone",theme.accent(),"Имя",true,()->{minecraft.keyboardHandler.setClipboard(model.alias());status("Имя скопировано: "+model.alias());},"",null));
                scrollList(rows,y,62);}
            case "music" -> {button("Библиотека треков",x,y+70,w,28,()->go("discs"));
                button("Пуск / пауза",x,y+104,w,28,BoomboxAudio::toggle);
                button(BoomboxAudio.repeatLabel(),x,y+138,w,28,()->{BoomboxAudio.cycleRepeat();rebuildWidgets();});
                addRenderableWidget(new PhoneMusicSlider(x,y+172,w,theme,false));
                addRenderableWidget(new PhoneMusicSlider(x,y+238,w,theme,true));
                button("Остановить",x,y+304,(w-6)/2,28,BoomboxAudio::stop);
                button("Цвет ремня",x+(w+6)/2,y+304,(w-6)/2,28,()->go("strapcolor"));}
            case "boomboxskins" -> {status("Выбери модель бумбокса в наковальне");}
            case "boombox" -> {button("Оформления бумбокса",x,top+ph-103,w,28,()->go("boomboxskins"));button("Переименование · "+boomboxPrice()+" модсов",x,top+ph-65,w,28,()->request("boombox","","",0)).active=data.buyerBalance()>=boomboxPrice();}
            case "elytra" -> {purchase=button((data.elytraUntil()>System.currentTimeMillis()?"Продлить":"Подключить")+" · "+data.elytraPrice()+" модсов",x,top+ph-65,w,28,()->request("elytra","","",0));purchase.active=data.elytraAvailable()&&data.buyerBalance()>=data.elytraPrice();}
            case "style" -> {
                var presets = mi9t()
                        ? List.of(new PhoneCaseColors.Preset("Carbon Black", 0x34363b),
                                new PhoneCaseColors.Preset("Flame Red", 0xba2547),
                                new PhoneCaseColors.Preset("Glacier Blue", 0x2868a3))
                        : melonPhone() ? List.of(new PhoneCaseColors.Preset("Арбуз", 0xffffff),
                                new PhoneCaseColors.Preset("Лайм", 0xd5ff9b),
                                new PhoneCaseColors.Preset("Лесной", 0x97be8e))
                        : PhoneCaseColors.forDevice(theme.device);
                int columns=presets.size()>4?3:2,cell=w/columns;
                for(int n=0;n<presets.size();n++){
                    var preset=presets.get(n);
                    button(preset.name(),x+n%columns*cell,y+n/columns*23,cell-3,21,()->{
                        red.setValue(""+(preset.rgb()>>16&255));green.setValue(""+(preset.rgb()>>8&255));blue.setValue(""+(preset.rgb()&255));
                    });
                }
                red=rgb(x,y+224,(data.phoneColor()>>16)&255,"R");green=rgb(x+w/3,y+224,(data.phoneColor()>>8)&255,"G");blue=rgb(x+2*w/3,y+224,data.phoneColor()&255,"B");
                button("Применить локально",x,top+ph-65,w,28,()->{int color=selectedColor();if(color<0)status("RGB: от 0 до 255");else request("paint","","",color);}).active=data.coins()>=data.paintPrice();
            }
            case "casino" -> {
                for(int i=0;i<3;i++){int bet=new int[]{10,50,100}[i];button(""+bet,x+i*(w/3+1),top+ph-107,w/3-3,27,()->{if(!spinPending&&System.currentTimeMillis()-spinStart>=2800){spinPending=true;spinRequested=System.currentTimeMillis();request("spin","","",bet);}});}
                button(data.dailyInSeconds()==0?"Бонус +200":"Бонус завтра",x,top+ph-71,w,26,()->request("daily","","",0)).active=data.dailyInSeconds()==0;
            }
            case "contactrequests" -> {
                var rows=new ArrayList<PhoneScrollList.Row>();
                rows.add(new PhoneScrollList.Row("Обмен контактами","Телефон в руке: Shift + ПКМ по игроку","",0,"",false,()->{},"",null));
                for(var value:RelayClient.list("contactRequests")){var r=value.getAsJsonObject();String id=r.get("account").getAsString(),nick=r.get("nick").getAsString();
                    rows.add(new PhoneScrollList.Row(nick,"Предлагает обменяться контактами","contacts",theme.accent(),"Принять",true,()->RelayClient.respondContact(id,true),"Отклонить",()->RelayClient.respondContact(id,false)));
                }
                scrollPanel=addRenderableWidget(new PhoneScrollList(x,y,w,top+ph-32-y,theme,listPositions.computeIfAbsent(app,k->new PhoneScrollList.Position()),rows,88));
            }
            case "max","contacts","phone" -> {
                if(!app.equals("max")||contact.isEmpty()){
                    button("Обмен контактами · "+RelayClient.list("contactRequests").size(),x,top+ph-55,app.equals("max")&&spyAllowed?(w-6)/2:w,24,()->go("contactrequests"));if(app.equals("phone")){
                        if(numberService)button("Номера и организации",x,top+ph-84,w,24,()->{numberBack="phone";go("numbers");});
                    }
                    if(app.equals("contacts")&&numberService)
                        button("Добавить по номеру",x,top+ph-84,w,24,()->{numberBack="contacts";go("numbers");});
                    contactList();if(app.equals("max")&&spyAllowed)button("Переписки",x+(w+6)/2,top+ph-55,(w-6)/2,24,()->spyOpen("list","","spyowners"));if(app.equals("max")){
                        button("+ Группа",left+pw-150,top+37,67,28,()->{creatingChannel=false;selectedMembers.clear();groupDraft="";go("groupcreate");}).transparent();
                        button("+ Канал",left+pw-80,top+37,66,28,()->{creatingChannel=true;selectedMembers.clear();groupDraft="";go("groupcreate");}).transparent();
                    }
                }
                else {
                    if(contact.startsWith("support:")){if(!contact.equals("support:"+data.self()))button(name().endsWith("Закрыто")?"Открыть":"Закрыть",left+pw-80,top+34,66,28,()->request("supportclose",contact,"",name().endsWith("Закрыто")?0:1)).transparent();}
                    else if(groupContact())button("Участники",left+pw-87,top+34,73,28,()->go("groupinfo")).transparent();
                    else button("Позвонить",left+pw-45,top+34,30,30,()->chooseCall(contact)).glyph("call",theme.accent());
                    chatMedia();
                    chatControls(x,w);
                }
            }
            case "gallery","attach" -> {var rows=new ArrayList<PhoneGallery.Entry>();
                String recipient=app.equals("attach")?contact:"",back=app.equals("attach")?"max":"gallery";
                for(String id:PhonePictureView.files())rows.add(new PhoneGallery.Entry(id,false,()->selectPhoto(id,recipient,back)));
                for(String id:PhoneVideoView.files())rows.add(new PhoneGallery.Entry(id,true,()->selectVideo(id,recipient,back)));
                rows.sort(Comparator.comparing(PhoneGallery.Entry::id).reversed());
                boolean capture = !laptop && app.equals("gallery");
                scrollPanel=addRenderableWidget(new PhoneGallery(left+16,y,pw-32,top+ph-(capture?67:28)-y,theme,listPositions.computeIfAbsent(app,k->new PhoneScrollList.Position()),rows));
                if(capture)button("Снимок экрана",x,top+ph-60,w,27,this::capturePhoneScreen);
            }

            case "photo","video" -> {
                boolean video=app.equals("video");
                if(video)button("Воспроизвести / пауза",x,top+ph-136,w,29,videoView::toggle);
                if(!photoRecipient.isEmpty()){
                    String send=video?"Отправить видео":"Отправить фото";
                    button(sendingPhoto?"Отправка…":send,x,top+ph-100,w,32,this::sendPhoto).active=!sendingPhoto;
                }else if(video?localVideo!=null:PhonePictureView.files().contains(picture)){
                    button("Поделиться в MAX",x,top+ph-100,w,32,this::shareMedia);
                }
                button(video?"Закрыть видео":"Закрыть фото",x,top+ph-64,w,32,this::closePhoto);
            }
            case "photoshare" -> {
                var rows=new ArrayList<PhoneScrollList.Row>();
                for(var target:data.contacts()){
                    var group=groups.get(target.id());
                    if(multiContact(target)&&(group==null||!group.canPost(data.self())))continue;
                    rows.add(new PhoneScrollList.Row(target.name(),"","max",0xff417cf1,"Выбрать",true,()->{
                        photoRecipient=target.id();
                        go(mediaShareBack);
                    },"",null));
                }
                if(!rows.isEmpty())scrollList(rows,y,54);
                else button("Нет доступных чатов",x,y,w,32,()->{}).active=false;
            }
        }
    }
    private EditBox discField(int x,int y,int w,int max,String value,String hint){
        var field=new PhoneEditBox(font,x+12,y,w-24,20,theme.text(),theme.muted());field.setBordered(false);field.setTextColor(theme.text());field.setMaxLength(max);field.setHint(PhoneTheme.label(hint));field.setValue(value);addRenderableWidget(field);return field;
    }

    private PhoneButton handFileWidgets(int x, int y, int w, String hint, Consumer<Path> select) {
        var field = discField(x, y + 6, w - 64, 1024, handFileDraft, hint);
        handFilePath = field;
        return button("Открыть", x + w - 60, y, 60, 28, () -> {
            String value = field.getValue().strip();
            if (value.isEmpty()) {
                status("Введите путь к файлу");
                return;
            }
            try {
                select.accept(Path.of(value));
            } catch (InvalidPathException invalid) {
                status("Некорректный путь");
            }
        });
    }
    private List<Integer> discSlots(){
        var slots=new ArrayList<Integer>();if(minecraft.player!=null)for(int i=0;i<36;i++)if(minecraft.player.getInventory().getItem(i).has(net.minecraft.core.component.DataComponents.JUKEBOX_PLAYABLE))slots.add(i);return slots;
    }
    private void chooseCall(String target){
        callBack=app;
        callTarget=target;
        goNow("callmode");
    }

    private void startContactCall(boolean video){
        goNow(callBack);
        request("dial",callTarget,"",video?1:0);
    }

    private void openWorldPhoto(String recipient){
        if(minecraft.level==null||minecraft.player==null||!comms.phase().equals("idle"))return;
        if(PhoneWallMount.mounted()){status("Сначала сними телефон со стены (Y)");return;}
        if(input!=null)draft=input.getValue();
        chatTools=false;
        worldPhotoBack=app;
        var target=VoiceTarget.current(recipient);
        worldPhoto=new PhoneWorldPhoto(minecraft,file->{
            boolean share=!recipient.isEmpty()&&target.equals(VoiceTarget.current(contact));
            selectPhoto(file,share?recipient:"",share?"max":"gallery");
        },file->{
            if(!recipient.isEmpty()&&target.equals(VoiceTarget.current(contact)))selectVideo(file,recipient,"max");
        });
        goNow("camera");
    }

    PhoneWorldPhoto worldPhoto(){
        return closingAt==0&&!flipCover()&&!hingeMoving()&&(app.equals("camera")||app.equals("round"))?worldPhoto:null;
    }

    private void closeWorldPhoto(){
        if(worldPhoto!=null)worldPhoto.close();
        worldPhoto=null;
        cameraShutter=null;
        photoDragging=false;
    }

    private int photoUnit(){return Math.max(1,Math.min((pw-18)/worldPhoto.ratioWidth(),(ph-223)/worldPhoto.ratioHeight()));}
    private int photoWidth(){return photoUnit()*worldPhoto.ratioWidth();}
    private int photoHeight(){return photoUnit()*worldPhoto.ratioHeight();}
    private int photoTop(){return top+90+(ph-223-photoHeight())/2;}

    private String cameraShutterLabel(){
        if(worldPhoto.recording())return "■ Стоп";
        return worldPhoto.videoMode()?"● Запись":"Снять фото";
    }

    private void renderWorldPhoto(GuiGraphicsExtractor g){
        int w=photoWidth(),h=photoHeight(),x=left+(pw-w)/2,y=photoTop();
        worldPhoto.draw(g,x,y,w,h);
        if(photoGrid){
            for(int i=1;i<3;i++){
                g.fill(x+w*i/3,y,x+w*i/3+1,y+h,0x68ffffff);
                g.fill(x,y+h*i/3,x+w,y+h*i/3+1,0x68ffffff);
            }
        }
        String label=worldPhoto.status().isEmpty()?(worldPhoto.videoMode()?"Видео":worldPhoto.selfie()?"Селфи":"Фото"):worldPhoto.status();
        int half=(font.width(label)+12)/2, middle=left+pw/2;
        PhoneButton.rounded(g,middle-half,y+h-22,half*2,16,6,0xb011151b);
        center(g,label,y+h-18,0xffffffff);
        if(cameraShutter!=null){
            String shutterLabel=cameraShutterLabel();
            if(!cameraShutter.getMessage().getString().equals(shutterLabel)) cameraShutter.setMessage(PhoneTheme.label(shutterLabel));
            cameraShutter.secondary(worldPhoto.videoMode()?0xffae3448:0xfff2f6f7,
                    worldPhoto.videoMode()?0xffffffff:0xff14212b);
        }
    }

    private void selectPhoto(String name,String recipient,String back){
        picture=name;photoRecipient=recipient;mediaBack=back;
        goNow("photo");
    }

    private void selectVideo(String name,String recipient,String back){
        localVideo=PhoneVideoView.directory().resolve(name);
        videoTransferId=UUID.randomUUID().toString().replace("-","");
        photoRecipient=recipient;mediaBack=back;
        videoView.load(localVideo);
        goNow("video");
    }

    private void shareMedia(){
        mediaShareBack=app;
        go("photoshare");
    }

    private void closePhoto(){
        photoRecipient="";picture="";localVideo=null;
        go(mediaBack);
    }
    private void back(){
        if (app.equals("ideas") && ideaView != IdeaView.WRITE && !PhoneIdeas.pending()) {
            if (ideaView == IdeaView.THREAD) {
                ideaView = IdeaView.LIST;
                loadIdeas();
            } else {
                ideaView = IdeaView.WRITE;
                rebuildWidgets();
            }
            return;
        }
        if(app.equals(BoardGameRelay.PET_ROOM)){goNow(PocketPet.APP);return;}
        if(app.equals("game_courier")){goNow(BoardGameRelay.COURIER_RACE);race=null;return;}
        if(app.equals("camera")){go(worldPhotoBack);return;}
        if(app.equals("callmode")){goNow(callBack);return;}
        if(app.equals("photo")||app.equals("video")){closePhoto();return;}
        if(app.equals("photoshare")){go(mediaShareBack);return;}
        if(app.equals("markup")){goNow("gallery");return;}
        if(controlHint){statusUntil=0;controlHint=false;statusGesture=false;}
        if(app.equals("wallpapers")&&wallpaperFromHome){wallpaperFromHome=false;go("home");return;}
        if(app.equals("navigator")&&railwayApp!=null&&railwayApp.back())return;
        if(app.equals("navstation")||app.equals("navroute")){go("navigator");return;}
        if(app.equals("numbers")){go(numberBack);return;}
        if(app.equals("organization")){go("numbers");return;}
        if(app.equals("callstandard")){go("foxcalls");return;}
        if(app.equals("updates")){go("settings");return;}
        if(app.equals("changelog")){go("updates");return;}
        if(app.equals("relaysettings")){go("settings");return;}
        if(app.equals("pinsetup")){settingPin=false;pinDraft="";go("security");return;}
        if(gameOpen()||app.equals("doom")||webApp(app)){go("home");return;}
        if(app.equals("round")){go("max");return;}
        if(app.equals("facepreview")){goNow("security");return;}
        if(app.equals("four")&&fourShowContacts){fourShowContacts=false;rebuildWidgets();return;}
        if(app.equals("spychat")){spyOpen(spyOwner,"","spychats");return;}
        if(app.equals("spychats")){spyOpen("list","","spyowners");return;}
        if(app.equals("spyowners")){go("max");return;}
        if(app.equals("discwrite")){go("discs");return;}

        if(app.equals("max")&&!contact.isEmpty()){contact="";go("max");}
        else if(app.equals("attach")||app.equals("photo"))go(contact.isEmpty()?"gallery":"max");
        else if(app.equals("groupcreate")||app.equals("groupinfo"))go("max");
        else if(app.equals("firmware")||app.equals("accent")||app.equals("wallpapers")||app.equals("style")||app.equals("about")||app.equals("sounds")||app.equals("security")||app.equals("tricks"))go("settings");
        else if(app.equals("strapcolor"))go("music");
        else if(app.equals("boomboxskins"))go("boombox");else if(app.equals("elytra")||app.equals("boombox"))go("shop");else go("home");
    }
    private record MenuRow(String id, int offset, int height, Runnable action) {}

    private void rowNavigation(String title, int y, java.util.function.Supplier<List<MenuRow>> entries, boolean chat) {
        contactNavigation = addWidget(new AbstractWidget(
                left + 14, y, pw - 30, Math.max(0, viewportBottom() - y), PhoneTheme.label(title)) {
            @Override protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int x, int y, float partial) {}
            @Override protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output) {
                defaultButtonNarrationText(output);
            }
            @Override public boolean isActive() {return super.isActive() && !entries.get().isEmpty();}
            @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean twice) {
                return false;
            }
            @Override public boolean keyPressed(KeyEvent event) {
                var rows = entries.get();
                int current = -1;
                for (int i = 0; i < rows.size(); i++) {
                    if (rows.get(i).id().equals(focusedContact)) {current = i; break;}
                }
                int key = event.key();
                if (confirmKey(key) && current >= 0) {
                    rows.get(current).action().run();
                    return true;
                }
                if (key != InputConstants.KEY_UP && key != InputConstants.KEY_DOWN && !confirmKey(key)) return false;
                int step = key == InputConstants.KEY_UP ? -1 : 1;
                int next = current < 0 && step < 0 ? rows.size() - 1 : current + step;
                if (next < 0 || next >= rows.size()) return false;
                var row = rows.get(next);
                focusedContact = row.id();
                int viewport = viewportBottom() - getY();
                int first = Math.min(row.offset(), row.offset() + row.height() - viewport);
                if (chat) {
                    int bottomOffset = chatLayout().height() - viewport;
                    chatTarget = Math.clamp(chatTarget, bottomOffset - row.offset(), bottomOffset - first);
                } else contactTarget = Math.clamp(contactTarget, first, row.offset());
                return true;
            }
        });
    }

    private void contactList() {
        rowNavigation("Контакты", viewportTop() + contactHeaderHeight(), () -> {
            var rows = new ArrayList<MenuRow>();
            for (var contact : contactRows()) rows.add(new MenuRow(contact.contact().id(), rows.size() * 48, 46,
                    () -> openContact(contact)));
            return rows;
        }, false);
    }

    private void channelMembers() {
        rowNavigation("Управление участниками", viewportTop(), () -> {
            var group = groups.get(contact);
            if (group == null || !group.channel() || !group.owner().equals(data.self())) return List.of();
            var rows = new ArrayList<MenuRow>();
            for (int i = 0; i < group.members().size(); i++) {
                String id = group.members().get(i);
                if (!id.equals(data.self())) rows.add(new MenuRow(id, i * 44, 44,
                        () -> request("channeladmin", contact, id, group.admins().contains(id) ? 0 : 1)));
            }
            return rows;
        }, false);
    }

    private void chatMedia() {
        rowNavigation("Вложения переписки", viewportTop(), () -> {
            var rows = new ArrayList<MenuRow>();
            for (var bubble : chatLayout().bubbles()) {
                var message = bubble.message();
                if (!message.mediaKind().equals("text")) rows.add(new MenuRow(mediaRowId(bubble), bubble.y(),
                        bubble.height(), () -> openChatMedia(message)));
            }
            return rows;
        }, true);
    }

    private static String mediaRowId(Bubble bubble) {
        var message = bubble.message();
        return message.time() + ":" + message.ref();
    }

    private void openChatMedia(PhoneData.Message message) {
        switch (message.mediaKind()) {
            case "voice" -> playVoice(message.ref());
            case "round" -> playRound(message.ref());
            case "video" -> {
                photoRecipient="";localVideo=null;mediaBack="max";
                videoView.load(RelayClient.getVideo(message.from(),message.ref()));
                goNow("video");
            }
            default -> selectPhoto(message.ref(),"","max");
        }
    }

    private boolean rowFocused(String id) {return getFocused() == contactNavigation && id.equals(focusedContact);}
    private static boolean confirmKey(int key) {
        return key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER || key == InputConstants.KEY_SPACE;
    }
    private void callAudio(){request("callaudio","","",(PhoneClient.callMicrophoneMuted?1:0)|(PhoneClient.callSpeakerMuted?2:0));}

    private void marketWidgets(int x, int y, int width) {
        var categories = MarketCategory.values();
        int gap = 4, padding = Math.min(width, 296) - gap * (categories.length - 1);
        for (var category : categories) padding -= font.width(PhoneTheme.label(category.label));
        padding /= categories.length;
        for (var category : categories) {
            int buttonWidth = font.width(PhoneTheme.label(category.label)) + padding;
            var tab = button(category.label, x, y, buttonWidth, 24, () -> {
                if (marketCategory == category) return;
                marketCategory = category;
                rebuildWidgets();
            });
            if (marketCategory != category) tab.secondary(theme.card(), theme.text());
            x += buttonWidth + gap;
        }

        var rows = new ArrayList<PhoneScrollList.Row>();
        for (String id : DOWNLOADS) {
            if (!distributionApp(id) || !marketCategory.includes(id)) continue;
            String key = installKey(id);
            boolean installed = theme.installed.contains(key);
            rows.add(new PhoneScrollList.Row(appTitle(id), installed ? "Установлено" : "Приложение", appIcon(id),
                    appColor(id), installing.equals(key) ? "Загрузка…" : installed ? "Открыть" : "Установить",
                    installing.isEmpty(), () -> {
                        if (installed) launchApp(id);
                        else {
                            installing = key;
                            installTicks = 0;
                            rebuildWidgets();
                        }
                    }, installed ? "Удалить" : "", installed ? () -> {
                        theme.installed.remove(key);
                        theme.recentApps.remove(id);
                        theme.save();
                        rebuildWidgets();
                    } : null));
        }
        scrollList(rows, y + 32, 96);
    }

    private void scrollList(List<PhoneScrollList.Row> rows,int y,int rowHeight){
        String position = app.equals("market") ? app + "." + marketCategory.name() : app;
        scrollPanel=addRenderableWidget(new PhoneScrollList(left+16,y,pw-32,top+ph-28-y,theme,listPositions.computeIfAbsent(position,k->new PhoneScrollList.Position()),rows,rows.stream().anyMatch(r->!r.action().isEmpty())?Math.max(96,rowHeight):rowHeight));
    }
    private List<PhoneData.Message> messages(){
        if(app.equals("spychat"))return List.copyOf(spyMessages);
        var result=new ArrayList<>(history.getOrDefault(contact,List.of()));
        for(var m:PhoneData.dialog(data.messages(),data.self(),contact))if(!result.contains(m))result.add(m);
        result.sort(Comparator.comparingLong(PhoneData.Message::time));return result;
    }
    private void chatControls(int x,int w){
        var group=groups.get(contact);
        if(groupContact()&&(group==null||!group.canPost(data.self())))return;
        int yy=top+ph-61;
        if(voiceRecording!=null){
            button("Отменить запись",x,yy,32,32,()->{cancelVoice();rebuildWidgets();}).glyph("delete",0xff4a3546);
            button("Отправить запись",x+w-32,yy,32,32,this::sendVoice).glyph("send",theme.accent()).active=
                    voiceRecording.started.isDone()&&!voiceRecording.started.isCompletedExceptionally()&&!voiceSendRequested&&!voiceUploading;
        }else{
            button(chatTools?"Закрыть вложения":"Вложения",x,yy,32,32,()->{draft=input.getValue();chatTools=!chatTools;rebuildWidgets();}).glyph(chatTools?"close":"attach",theme.surface());
            input=new PhoneEditBox(font,x+48,yy+9,w-134,20,theme.text(),theme.muted());
            input.setBordered(false);input.setTextColor(theme.text());input.setTextShadow(false);input.setMaxLength(256);
            input.setHint(PhoneTheme.label("Сообщение…"));input.setValue(draft);addRenderableWidget(input);
            button("Записать голосовое",x+w-68,yy,32,32,this::startVoice).glyph("mic",theme.surface());
            button("Отправить",x+w-32,yy,32,32,this::sendMessage).glyph("send",theme.accent());
            if(chatTools){
                int cell=(w-20)/3;
                button("Камера",x+6,yy-69,cell,49,()->openWorldPhoto(contact)).secondary(theme.surface(),theme.text());
                button("Галерея",x+9+cell,yy-69,cell,49,()->{chatTools=false;go("attach");}).secondary(theme.surface(),theme.text());
                button("Кружок",x+12+2*cell,yy-69,cell,49,this::openRoundComposer).secondary(theme.surface(),theme.text());
            }
        }
    }
    private ChatLayout chatLayout(){
        var bubbles=new ArrayList<Bubble>();int yy=8,maxWidth=Math.max(80,pw-58);
        for(var m:messages()){
            boolean mine=m.from().equals(app.equals("spychat")?spyOwner:data.self()),plain=m.mediaKind().equals("text");
            var lines=font.split(PhoneTheme.label(m.body()),maxWidth-20);
            int contentWidth=0;for(var line:lines)contentWidth=Math.max(contentWidth,font.width(line));
            int bw=plain?Math.clamp(contentWidth+20,60,maxWidth):maxWidth;
            if(!mine)bw=Math.max(bw,Math.min(maxWidth,font.width(PhoneTheme.label(m.fromName()))+20));
            int bh=plain?Math.max(1,lines.size())*11+27:m.mediaKind().equals("round")?164:82;
            if(!mine)bh+=12;
            bubbles.add(new Bubble(m,left+16+(mine?pw-32-bw:0),yy,bw,bh));yy+=bh+8;
        }
        return new ChatLayout(bubbles,yy);
    }
    private boolean conversation(){return app.equals("spychat")||(app.equals("max")&&!contact.isEmpty());}
    private boolean contactListOpen(){return app.equals("groupinfo")||app.equals("spyowners")||app.equals("spychats")||app.equals("groupcreate")|| app.equals("contacts")||app.equals("phone")||(app.equals("max")&&contact.isEmpty());}
    private int viewportTop(){return top+(app.equals("groupcreate")?115:watched&&app.equals("max")?101:72);}
    private int viewportBottom(){if(app.equals("phone"))return top+ph-(numberService?106:77);if(app.equals("contacts")&&numberService)return top+ph-106;return top+ph-(conversation()||(app.equals("max")&&contact.isEmpty())||app.equals("groupinfo")||app.equals("groupcreate")||app.equals("contacts")||(spyAllowed&&app.equals("max"))?77:27);}
    private void animateScroll(){
        long now=System.nanoTime();double dt=lastFrame==0?.016:Math.min(.1,(now-lastFrame)/1e9);lastFrame=now;
        double f=1-Math.exp(-18*dt);
        chatScroll+=(chatTarget-chatScroll)*f;contactScroll+=(contactTarget-contactScroll)*f;
    }
    private void scrollbar(GuiGraphicsExtractor g,int contentHeight,boolean chat){
        int a=viewportTop(),height=viewportBottom()-a;scrollLimit=Math.max(0,contentHeight-height);
        if(scrollLimit<=0)return;
        int thumb=Math.max(22,(int)(height*(double)height/contentHeight));
        double position=chat?1-chatScroll/scrollLimit:contactScroll/scrollLimit;
        PhoneButton.rounded(g,left+pw-8,a+(int)((height-thumb)*Math.clamp(position,0,1)),3,thumb,1,(theme.accentText()&0xffffff)|0x88000000);
    }
    private List<ContactRow> contactRows(){
        var contacts=app.equals("spyowners")?spyOwners:app.equals("spychats")?spyChats:app.equals("groupcreate")?data.contacts().stream().filter(c->!c.id().startsWith("support:")&&!c.id().equals(data.self())&&!multiContact(c)).toList():(app.equals("phone")||app.equals("contacts"))?data.contacts().stream().filter(c->!multiContact(c)&&!c.id().startsWith("support:")).toList():data.contacts();
        boolean numberBook=app.equals("phone")||app.equals("contacts");
        var directory=RelayClient.phoneDirectory();
        var privateContacts=new HashSet<String>();
        if(numberBook&&directory.has("savedContacts")){
            var merged=new LinkedHashMap<String,PhoneData.Contact>();
            for(var entry:contacts)merged.put(entry.id(),entry);
            for(var entry:directory.getAsJsonArray("savedContacts")){
                var saved=entry.getAsJsonObject();
                String id=saved.get("account").getAsString();
                if(!merged.containsKey(id)){
                    privateContacts.add(id);
                    merged.put(id,new PhoneData.Contact(id,saved.get("nick").getAsString(),saved.get("online").getAsBoolean()));
                }
            }
            contacts=merged.values().stream().sorted(Comparator.comparing(PhoneData.Contact::name,String.CASE_INSENSITIVE_ORDER)).toList();
        }
        if(app.equals("max"))contacts=contacts.stream().sorted(Comparator.comparingInt(c->c.id().startsWith("support:")?0:1)).toList();
        var numbers=numberBook?directory.getAsJsonObject("contactNumbers"):null;
        return contacts.stream().map(contact -> new ContactRow(contact,
                numbers != null && numbers.has(contact.id()) ? numbers.get(contact.id()).getAsString() : "",
                privateContacts.contains(contact.id()))).toList();
    }

    private record ContactRow(PhoneData.Contact contact, String number, boolean saved) {}

    private void openContact(ContactRow row) {
        var c = row.contact();
        if(app.equals("spyowners")){spyOpen(c.id(),"","spychats");return;}
        if(app.equals("spychats")){spyOpen(spyOwner,c.id(),"spychat");return;}
        if(app.equals("groupcreate")){if(!selectedMembers.remove(c.id()))selectedMembers.add(c.id());rebuildWidgets();return;}
        if(!row.number().isEmpty()&&(app.equals("phone")||row.saved())){dialNumber(row.number());return;}
        contact=c.id();chatScroll=chatTarget=0;
        if(app.equals("phone"))chooseCall(contact);else go("max");
    }

    private int contactHeaderHeight() { return app.equals("max") ? (PhoneWebcam.available() ? 30 : 44) : 0; }

    private void renderContacts(GuiGraphicsExtractor g,int fg,int muted){
        var contacts = contactRows();
        if(app.equals("max")){
            text(g,font.plainSubstrByWidth("Сообщения хранятся в базе MAX",pw-36),left+18,viewportTop()+2,muted);
            text(g,font.plainSubstrByWidth("Оператор имеет доступ к базе",pw-36),left+18,viewportTop()+14,muted);
            if(!PhoneWebcam.available())text(g,font.plainSubstrByWidth("Для видеосообщений установите Webcam",pw-36),left+18,viewportTop()+28,theme.accent());
        }
        int maxHeader=contactHeaderHeight();
        int a=viewportTop()+maxHeader,b=viewportBottom(),height=contacts.size()*48;
        scrollLimit=Math.max(0,height-(b-a));contactTarget=Math.clamp(contactTarget,0,scrollLimit);contactScroll=Math.clamp(contactScroll,0,scrollLimit);
        g.enableScissor(left+10,a,left+pw-10,b);
        for(int i=0;i<contacts.size();i++){
            var row=contacts.get(i);var c=row.contact();int yy=a+i*48-(int)contactScroll;if(yy+46<=a||yy>=b)continue;
            if (rowFocused(c.id())) {
                PhoneButton.focusRing(g,left+14,yy,pw-30,46,0xffd5e5ff);
            }
            int[] palette={0xff5679b8,0xff7d69b7,0xff4e9082,0xffb47758,0xffa76587};
            int avatarIndex=Math.floorMod(c.id().hashCode(),palette.length);
            PhoneIcons.draw(g,"avatar_gradient_"+avatarIndex,left+33,yy+21,36,0xffffffff);
            String symbol=c.id().startsWith("support:")?"avatar_support":c.name().startsWith("Канал · ")?"avatar_channel":multiContact(c)?"avatar_group":"";
            if(!symbol.isEmpty())PhoneIcons.draw(g,symbol.replace("avatar_","avatar_centered_"),left+33,yy+21,36,0xffffffff);
            else if(!PhoneAvatars.draw(g,c.id(),left+33,yy+21,36)){String initial=c.name().isBlank()?"?":new String(Character.toChars(c.name().strip().codePointAt(0))).toUpperCase(Locale.ROOT);PhoneTypography.centered(g,font,initial,left+33,yy+14,14,22,0xffffffff);}
            text(g,font.plainSubstrByWidth(c.name(),pw-84),left+60,yy+9,fg);
            String presence=c.online()?"В сети":"Не в сети";
            String number=row.number();
            String phoneContactStatus=number.isEmpty()?presence:font.plainSubstrByWidth(number+" · "+presence,pw-84);
            text(g,app.equals("groupcreate")?(selectedMembers.contains(c.id())?"✓ Выбран":"Выбрать"):c.id().startsWith("support:")?(c.name().endsWith("Закрыто")?"Закрыто · Напишите, чтобы открыть":"Открыто · Администрация"):c.name().startsWith("Канал · ")?"Канал":multiContact(c)?"Групповой чат":phoneContactStatus,left+60,yy+25,c.online()?0xff63c99a:muted);
            contentHits.add(new Hit(left+14,Math.max(a,yy),pw-30,Math.min(b,yy+46)-Math.max(a,yy),
                    () -> openContact(row)));
        }
        if(contacts.isEmpty())text(g,"Пока нет контактов",left+18,a+12,muted);

        g.disableScissor();scrollbar(g,height+maxHeader,false);
    }
    private void renderChat(GuiGraphicsExtractor g,int fg,int muted){
        var layout=chatLayout();int a=viewportTop(),b=viewportBottom(),height=b-a;
        scrollLimit=Math.max(0,layout.height()-height);chatTarget=Math.clamp(chatTarget,0,scrollLimit);chatScroll=Math.clamp(chatScroll,0,scrollLimit);
        int origin=b-layout.height()+(int)chatScroll;
        if(layout.height()<height)origin=a;
        g.enableScissor(left+10,a,left+pw-10,b);
        for(var bubble:layout.bubbles()){
            var m=bubble.message();boolean mine=m.from().equals(app.equals("spychat")?spyOwner:data.self());int xx=bubble.x(),yy=origin+bubble.y(),bw=bubble.width(),bh=bubble.height();
            if(yy+bh<a||yy>=b)continue;
            PhoneButton.rounded(g,xx,yy,bw,bh,12,mine?theme.selected():theme.card());
            int contentY=yy+9;
            if(!mine){text(g,font.plainSubstrByWidth(m.fromName(),bw-20),xx+10,contentY,theme.accentText());contentY+=12;}
            if(m.mediaKind().equals("text")){
                for(var line:font.split(PhoneTheme.label(m.body()),bw-20)){PhoneTypography.draw(g,font,line,xx+10,contentY,fg);contentY+=11;}
            }else if(m.mediaKind().equals("voice")){
                PhoneIcons.draw(g,voiceRef.equals(m.ref())&&mediaSound!=null&&mediaSound.isRunning()?"stop":"play",xx+23,contentY+17,0xffffffff);
                for(int k=0;k<18;k++){int hh=3+(int)(Math.abs(Math.sin(k*1.73))*18);PhoneButton.rounded(g,xx+44+k*6,contentY+18-hh/2,2,hh,1,theme.accentText());}
                text(g,"Голосовое · "+m.duration()+" с",xx+10,contentY+42,muted);
            }else if(m.mediaKind().equals("round")){
                PhoneButton.rounded(g,xx+(bw-120)/2,contentY,120,120,60,theme.selected());
                PhoneIcons.draw(g,"play",xx+bw/2,contentY+60,40,0xffffffff);
                text(g,"Кружок · "+m.duration()+" с",xx+10,contentY+126,muted);
            }else if(m.mediaKind().equals("video")){
                PhoneIcons.draw(g,"play",xx+25,contentY+18,theme.accentText());
                text(g,"Видео · "+m.duration()+" с",xx+48,contentY+11,fg);
                text(g,"Нажмите, чтобы открыть",xx+10,contentY+42,muted);
            }else{
                PhoneIcons.draw(g,"photo",xx+25,contentY+18,theme.accentText());
                text(g,"Фотография",xx+48,contentY+11,fg);text(g,"Нажмите, чтобы открыть",xx+10,contentY+42,muted);
            }
            String time=Instant.ofEpochMilli(m.time()).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"));
            text(g,time,xx+bw-10-font.width(PhoneTheme.label(time)),yy+bh-13,muted);
            if(!app.equals("spychat")&&!m.mediaKind().equals("text")){
                if(rowFocused(mediaRowId(bubble))) PhoneButton.focusRing(g,xx,yy,bw,bh,0xffd5e5ff);
                contentHits.add(new Hit(xx,Math.max(a,yy),bw,Math.min(b,yy+bh)-Math.max(a,yy),()->openChatMedia(m)));
            }
        }
        if(layout.bubbles().isEmpty())text(g,"Начните переписку",left+25,a+20,muted);
        g.disableScissor();scrollbar(g,layout.height(),true);
        if(app.equals("spychat")){text(g,"Только чтение",left+18,top+ph-47,muted);return;}
        var group=groups.get(contact);if(groupContact()&&(group==null||!group.canPost(data.self()))){text(g,"Публикуют только администраторы",left+18,top+ph-47,muted);return;}
        int x=left+16,w=pw-32,yy=top+ph-61;
        if(voiceRecording!=null){
            PhoneButton.rounded(g,x+38,yy,w-76,32,theme.card());
            long seconds=Math.min(RoundMessages.VOICE_SECONDS,(System.currentTimeMillis()-voiceStarted)/1000);
            String recording=voiceSendRequested||voiceUploading?"Отправка…":voiceRecording.result.isDone()?"Запись готова":"● "+seconds+" / "+RoundMessages.VOICE_SECONDS+" с";
            PhoneTypography.centered(g,font,recording,x+w/2,yy+11,10,w-84,0xffff7289);
        }else {
            PhoneButton.rounded(g,x+40,yy,w-112,32,16,theme.card());
            if(chatTools)PhoneButton.rounded(g,x,yy-80,w,74,18,theme.card());
        }
    }
    private boolean pickColor(double x,double y){
        double dx=x-(left+pw/2.0),dy=y-(top+77+119);double r=Math.hypot(dx,dy);
        if(r>68)return false;
        int color=java.awt.Color.HSBtoRGB((float)((Math.atan2(dy,dx)/(2*Math.PI)+1)%1),(float)Math.min(1,r/64),1)&0xffffff;
        if(selectedColor()!=color){red.setValue(""+(color>>16&255));green.setValue(""+(color>>8&255));blue.setValue(""+(color&255));}return true;
    }
    private EditBox rgb(int x,int y,int value,String label){
        var field=new PhoneEditBox(font,x+8,y,(pw-32)/3-16,20,theme.text(),theme.muted());field.setBordered(false);field.setTextColor(theme.text());field.setMaxLength(3);field.setValue(""+value);addRenderableWidget(field);return field;
    }
    private int selectedColor(){try{int r=Integer.parseInt(red.getValue()),g=Integer.parseInt(green.getValue()),b=Integer.parseInt(blue.getValue());return r<0||g<0||b<0||r>255||g>255||b>255?-1:(r<<16)|(g<<8)|b;}catch(Exception e){return -1;}}
    private void sendPhoto(){
        if(sendingPhoto||photoRecipient.isEmpty())return;
        if(!RelayClient.readyForAttachments()){status(RelayClient.displayStatus());return;}
        var target=VoiceTarget.current(photoRecipient);
        if(app.equals("video")){uploadVideo(target);return;}
        Path folder=minecraft.gameDirectory.toPath().resolve("screenshots").normalize();
        Path source=folder.resolve(picture).normalize();
        if(!folder.equals(source.getParent()))return;
        String selection=picture;
        sendingPhoto=true;rebuildWidgets();
        java.util.concurrent.CompletableFuture.supplyAsync(()->{
            try{return PhotoMessages.encode(source);}
            catch(Exception error){throw new java.util.concurrent.CompletionException(error);}
        },net.minecraft.util.Util.ioPool()).whenComplete((parts,error)->minecraft.execute(()->{
            if(error!=null){mediaSent("photo",selection,target,"Не удалось подготовить фото");return;}
            if(!target.equals(VoiceTarget.current(target.contact))){
                mediaSent("photo",selection,target,"Соединение изменилось");return;
            }
            if(!RelayClient.photo(target.contact,parts,failure->mediaSent("photo",selection,target,failure))){
                mediaSent("photo",selection,target,RelayClient.displayStatus());
            }
        }));
    }

    private void uploadVideo(VoiceTarget target){
        if(localVideo==null)return;
        if(!RelayClient.supportsVideo()){status("Сервис MAX ещё не поддерживает видео");return;}
        Path source=localVideo;
        String id=videoTransferId;
        sendingPhoto=true;rebuildWidgets();
        java.util.concurrent.CompletableFuture.supplyAsync(()->{
            try{return PhoneVideoFile.forSharing(source,RelayClient.VIDEO_LIMIT);}
            catch(java.io.IOException error){throw new java.util.concurrent.CompletionException(error);}
        },net.minecraft.util.Util.ioPool()).whenComplete((bytes,error)->minecraft.execute(()->{
            if(error!=null){mediaSent("video",id,target,PhoneVideoView.failure(error));return;}
            if(!target.equals(VoiceTarget.current(target.contact))){
                mediaSent("video",id,target,"Соединение изменилось");return;
            }
            RelayClient.sendVideo(target.contact,id,bytes).whenComplete((unused,failure)->minecraft.execute(()->
                    mediaSent("video",id,target,failure==null?null:PhoneVideoView.failure(failure))));
        }));
    }

    private void mediaSent(String kind,String selection,VoiceTarget target,String failure){
        sendingPhoto=false;
        if(minecraft.gui.screen()!=this)return;
        boolean video=kind.equals("video");
        if(failure==null&&app.equals(kind)&&selection.equals(video?videoTransferId:picture)
                &&target.contact.equals(photoRecipient)&&target.equals(VoiceTarget.current(target.contact))){
            contact=photoRecipient;photoRecipient="";go("max");
        }else rebuildWidgets();
        status(failure!=null?failure:video?"Видео отправлено":"Фото отправлено");
    }
    private void sendMessage(){if(input==null||input.getValue().isBlank())return;request("message",contact,input.getValue(),0);input.setValue("");draft="";chatScroll=chatTarget=0;}
    static int logicalKey(int code){
        if(code>=InputConstants.KEY_1&&code<=InputConstants.KEY_9)return 49+code-InputConstants.KEY_1;
        if(code==InputConstants.KEY_0)return 48;
        if(code>=InputConstants.KEY_NUMPAD1&&code<=InputConstants.KEY_NUMPAD9)return 321+code-InputConstants.KEY_NUMPAD1;
        return switch(code){case InputConstants.KEY_NUMPAD0->320;case InputConstants.KEY_ESCAPE->256;case InputConstants.KEY_RETURN->257;case InputConstants.KEY_NUMPADENTER->335;case InputConstants.KEY_BACKSPACE->259;case InputConstants.KEY_LEFT->263;case InputConstants.KEY_RIGHT->262;case InputConstants.KEY_UP->265;case InputConstants.KEY_DOWN->264;case InputConstants.KEY_SPACE->32;case InputConstants.KEY_A->65;case InputConstants.KEY_D->68;case InputConstants.KEY_W->87;case InputConstants.KEY_S->83;case InputConstants.KEY_P->80;default->-1;};
    }
    private static int webMods(int mods){return ((mods&InputConstants.MOD_CONTROL)!=0?128:0)|((mods&InputConstants.MOD_SHIFT)!=0?64:0)|((mods&InputConstants.MOD_ALT)!=0?512:0);}
    private static int webKey(int scan){int key=PlatformKeys.legacy(scan);if(key>=321&&key<=329)return 49+key-321;if(key==320)return 48;if(key>=65&&key<=90||key>=48&&key<=57)return key;return switch(key){case 257,335->10;case 259->8;case 258->9;case 263->37;case 265->38;case 262->39;case 264->40;case 261->127;case 268->36;case 269->35;case 32->32;default->0;};}
    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent event){if(hardware!=null)hardware.typed(event.codepoint());if(flipCover()||hingeMoving()||theme.bricked)return true;if(webOpen()&&webFocus&&(browserAddress==null||!browserAddress.isFocused())){browser.text(new String(Character.toChars(event.codepoint())));return true;}return super.charTyped(event);}
    private void toggleWebMenu() {
        webMenu = !webMenu;
        webFocus = false;
        webTextFocus(false);
        rebuildWidgets();
    }

    private void webMenuWidgets() {
        webMenuButton("Обновить", 0, () -> { if (!browser.homePage()) browser.reload(); });
        webMenuButton("Копировать ссылку", 1, () -> minecraft.keyboardHandler.setClipboard(browser.url()));
        webMenuButton("Главная", 2, () -> {
            if (app.equals("browser")) browser.home();
            else browser.navigate(PhoneBrowser.startUrl(app));
        });
        if (canRotate()) webMenuButton("Повернуть экран", 3, this::toggleOrientation);
        if (handDisplay && !browser.homePage()) webMenuButton("К странице", 3, () -> {
            setFocused(null);
            webFocus = true;
            syncWebTextFocus();
        });
    }

    private void webMenuButton(String label, int row, Runnable action) {
        var item = button(label, left+pw-162, top+69+row*27, 142, 25, () -> {
            webMenu = false;
            action.run();
            rebuildWidgets();
        }).transparent();
        if (row == 0) setFocused(item);
    }

    @Override public boolean keyPressed(KeyEvent event){
        if(hardware!=null)hardware.physical(event.key(),true);
        int key=logicalKey(event.key());
        if (PhoneHandMode.raised() && PhoneHandMode.matchesBind(event)) { onClose(); return true; }
        if (fromHand && event.key() == InputConstants.KEY_ESCAPE) { onClose(); return true; }
        if (fromHand && PhoneCallView.matchesOpenKey(event)) {
            if (handDisplay || comms.phase().equals("idle")) handDisplay(!handDisplay);
            else PhoneCallView.minimize();
            return true;
        }
        if (fromHand && foldable != null && PhoneHandMode.matchesHingeBind(event)) {
            toggleHandsetHinge();
            hingeAt = 0;
            rebuildWidgets();
            return true;
        }
        if(!comms.phase().equals("idle")&&(event.key()==InputConstants.KEY_ESCAPE||PhoneCallView.matchesOpenKey(event))){
            PhoneCallView.minimize();return true;
        }
        if(noticeVisible()){
            if(key==256)noticeAction(false);
            if(key==257||key==335)noticeAction(true);
            return true;
        }
        if(closingAt>0)return true;
        if(flipCover()||hingeMoving()){if(key==256)onClose();return true;}
        if(theme.bricked){if(key==256)onClose();return true;}
        if(event.key()==InputConstants.KEY_S&&event.hasControlDown()&&event.hasShiftDown()){capturePhoneScreen();return true;}
        if(!handDisplay&&app.equals("doom")&&doom!=null&&event.key()==InputConstants.KEY_F8){doomCapture(!doomMouse);doomOverlay=!doomMouse;doomSettings=false;doomControls=false;rebuildWidgets();return true;}
        if(app.equals("doom")&&doomFullscreen&&(event.key()==InputConstants.KEY_F10||(event.key()==InputConstants.KEY_ESCAPE&&!doomOverlay))){doomCapture(false);doomOverlay=!doomOverlay;doomSettings=false;rebuildWidgets();return true;}
        if(!handDisplay&&app.equals("doom")&&event.key()==InputConstants.KEY_F9){doomFullscreen();return true;}
        if(!handDisplay&&app.equals("doom")&&doom!=null&&(event.key()==InputConstants.KEY_GRAVE||event.keycode()==53)&&(event.modifiers()&InputConstants.MOD_ALT)!=0){doomCapture(!doomMouse);return true;}
        if(app.equals("doom")&&doom!=null&&!lockVisible()&&comms.phase().equals("idle")&&(!handDisplay||!doomOverlay)){
            if (handDisplay && !(key >= 262 && key <= 265 || event.isConfirmation())) return false;
            doom.key(PhoneDoom.scan(event.key()),true);
            return true;
        }
        if(laptop&&laptopStart&&(key==257||key==335)&&!desktopEntries().isEmpty()){desktopLaunch(desktopEntries().getFirst());return true;}
        if(laptop&&key==256&&laptopStart){laptopStart=false;laptopPower=false;rebuildWidgets();return true;}
        if(key==256&&homeMenu){closeHomeMenu();return true;}
        if(webOpen()&&key==256&&webMenu){toggleWebMenu();return true;}
        if (webOpen() && handDisplay && event.key() == InputConstants.KEY_F4) {
            if (webMenu) toggleWebMenu();
            else {
                webFocus = !webFocus;
                if (webFocus) setFocused(null);
                syncWebTextFocus();
            }
            return true;
        }
        if(!handDisplay&&app.equals("camera")&&worldPhoto()!=null&&event.key()==InputConstants.KEY_SPACE){worldPhoto.take();return true;}
        if(key==256&&(app.equals("markup")||app.equals("callmode")||app.equals("camera")||app.equals("photo")||app.equals("video")||app.equals("photoshare")||app.equals("attach")||app.equals("round")||app.equals("facepreview")||gameOpen()&&PhoneArcadeInput.supports(game)||app.equals(BoardGameRelay.PET_ROOM))){back();return true;}
        if(key==256){if(handDisplay&&!app.equals("home")&&!lockVisible())back();else onClose();return true;}
        if(theme.bricked)return true;
        if (webOpen() && webFocus && handDisplay && event.key() == InputConstants.KEY_TAB && event.hasControlDown()) {
            webFocus = false;
            webTextFocus(false);
        }
        if(webOpen()){if(browserAddress!=null&&browserAddress.isFocused()){if(key==257||key==335){browserNavigate();return true;}}else if(webFocus){if(event.key()==InputConstants.KEY_V&&(event.modifiers()&InputConstants.MOD_CONTROL)!=0){browser.text(minecraft.keyboardHandler.getClipboard());return true;}browser.key(webKey(event.key()),webMods(event.modifiers()),true);return true;}}
        if(lockVisible()||app.equals("pinsetup")){
            if(lockMode.equals("pin")||app.equals("pinsetup")){
                if(key>=48&&key<=57){pinDigit(""+(key-48));return true;}
                if(key>=320&&key<=329){pinDigit(""+(key-320));return true;}
                if(key==259){pinDigit("⌫");return true;}
            }
            if(lockVisible()&&lockMode.equals("lock")&&getFocused()==null&&(key==265||key==257||key==32)){unlockGesture();return true;}
            if(handDisplay) return handTab(event) || menuKey(event);
            return true;
        }
        if(app.equals("home")&&comms.phase().equals("idle")){
            if (handDisplay && !homeMenu && event.key() == InputConstants.KEY_F10 && event.hasShiftDown()) {
                openHomeMenu(left + pw / 2.0 - 82, top + ph / 2.0 - 38);
                return true;
            }
            if(!handDisplay&&(key==263||key==262)){turnHome(key==262?1:-1);return true;}
            if(handDisplay&&!homeMenu&&(event.key()==InputConstants.KEY_PAGEUP||event.key()==InputConstants.KEY_PAGEDOWN)){
                turnHome(event.key()==InputConstants.KEY_PAGEDOWN?1:-1);return true;
            }
        }
        if (markupKey(event, key) || handTab(event)) return true;
        if(gameOpen()&&comms.phase().equals("idle")){
            if (handDisplay) {
                if (game.over || game.paused || getFocused() != arcadeKeyboard) return menuKey(event);
                if (!(key >= 262 && key <= 265 || event.isConfirmation())) return false;
                handGameKey(event, key);
                return true;
            }
            if (PhoneArcadeInput.supports(game) && event.key() == InputConstants.KEY_TAB) return handTab(event) || menuKey(event);
            if (getFocused() != null && PhoneArcadeInput.supports(game) && event.isConfirmation()
                    && key != 80 && menuKey(event)) return true;
            if(game.over||game.paused){
                if((key==257||key==335)&&getFocused()==null){
                    if(game.over)restartGame();
                    else {game.paused=false;rebuildWidgets();}
                    return true;
                }
                if(key!=80)return menuKey(event);
            }
            if (key == 80) arcadeInput.cancel();
            game.key(key);
            return true;
        }
        if(handDisplay&&dialButton!=null&&dialButton.active){
            if(event.key()==InputConstants.KEY_DOWN&&getFocused()==numberField){
                setFocused(dialButton);
                return true;
            }
            if(event.key()==InputConstants.KEY_UP&&getFocused()==dialButton){
                setFocused(numberField);
                return true;
            }
        }
        if((key==257||key==335)&&numberField!=null&&numberField.isFocused()){
            if(numberService)dialNumber(numberField.getValue());
            return true;
        }
        if((key==257||key==335)&&input!=null&&input.isFocused()){sendMessage();return true;}
        if(handDisplay&&key>=262&&key<=265&&getFocused()==null){
            if (contactNavigation != null && contactNavigation.isActive()) {
                setFocused(contactNavigation);
                contactNavigation.keyPressed(event);
                return true;
            }
            for(var child:keyboardWidgets()){
                if(child instanceof PhoneScrollList list && list.focusFirst()){
                    setFocused(list);
                    return true;
                }
                if(child.getY()>=top+70 && child.getY()<top+ph-20){
                    setFocused(child);
                    if (child instanceof PhoneGallery gallery) gallery.keyPressed(event);
                    return true;
                }
            }
        }
        return menuKey(event);
    }
    @Override public boolean keyReleased(KeyEvent event) {
        int key = event.key();
        if (hardware != null) hardware.physical(key, false);
        if (theme.bricked) return true;
        if (gameOpen() && game.kind == PhoneGame.Kind.DINO) {
            if (key == InputConstants.KEY_UP || (handDisplay ? event.isConfirmation()
                    : key == InputConstants.KEY_SPACE || key == InputConstants.KEY_W)) game.dino.releaseJump();
            if (key == InputConstants.KEY_DOWN || !handDisplay && key == InputConstants.KEY_S) game.dino.duck(false);
        }
        if (webOpen() && webFocus) {
            browser.key(webKey(key), webMods(event.modifiers()), false);
            return true;
        }
        if (app.equals("doom") && doom != null) {
            doom.key(PhoneDoom.scan(key), false);
            return true;
        }
        return super.keyReleased(event);
    }
    void restoreLauncher() {
        minecraft.gui.setScreen(fromHand ? null : this);
        if (fromHand) PhoneHandMode.refreshLauncher();
    }

    @Override public void onClose(){
        closeWorldPhoto();cancelCamera();cancelVoice();stopAudio();webTextFocus(false);
        if(browser!=null){browser.detach();browser=null;}
        if (fromHand && minecraft.gui.screen() == this) {
            if (doomMouse) doomCapture(false);
            restoreLauncher();
            return;
        }
        if(closingAt==0){if(doomMouse)doomCapture(false);if(doom!=null){doom.close();doom=null;}closingHinge=handsetHinge();closingAt=System.currentTimeMillis();}
    }

    @Override public void tick(){
        if (heldPhone != null && (heldPhone != PhoneHandMode.heldPhone() || !heldPhone.stillHeld(minecraft))) {
            minecraft.gui.setScreen(null);
            return;
        }
        if (app.equals("ideas") && ideaRevision != PhoneIdeas.revision()) rebuildWidgets();
        if (handLaunchPending && comms.phase().equals("idle")) launchHandApp();
        PhoneClient.tick(this);if(hardware!=null)hardware.tick();
        if(updateView!=UpdateFeed.state){updateView=UpdateFeed.state;if(app.equals("updates")||app.equals("settings"))rebuildWidgets();}
        showNotices();
        if(app.equals("facepreview")&&faceScanAt!=0&&System.currentTimeMillis()-faceScanAt>=1500){
            faceScanAt=0;
            theme.facePreviewRegistered=true;
            theme.save();
            status("Face ID зарегистрирован");
            rebuildWidgets();
        }

        syncWebTextFocus();
        
        if(vpnConnecting&&vpnRolled&&ticks-vpnStartedTick>360){vpnConnecting=false;status("VPN не ответил. Попробуйте позже");rebuildWidgets();}
        if(vpnConnecting&&!vpnRolled&&ticks-vpnStartedTick>=120){vpnRolled=true;status("VPN — игровое приложение; соединение MAX задаётся в настройках сервиса");vpnConnecting=false;}
        if(railwayApp!=null&&app.equals("navigator"))railwayApp.tick();
        long now=System.currentTimeMillis();
        if(spinPending&&now-spinRequested>8000){spinPending=false;status("Нет ответа на ставку. Баланс обновляется сервером");request("sync","","",0);}
        if(app.equals("durak")&&now-cardsPoll>5000)cardsAction("list","",0);
        if(app.equals("telegram")&&!telegramNotice&&now-appAt>=1400){telegramNotice=true;status("Telegram: подключение заблокировано");rebuildWidgets();}
        if(!spinResult.isEmpty()&&now-spinStart>=2400){status(spinResult);spinResult="";}
        if(navLoading&&now-navRequested>15000){navLoading=false;navigation=new PhoneNavigator.Data(navSerial,0,0,List.of(),List.of(),"Нет ответа от сервера. Обновите мод на сервере и попробуйте снова");if(app.startsWith("nav"))rebuildWidgets();}
        if(appClosingAt>0&&now-appClosingAt>=(laptop?260:APP_CLOSE_MS))goNow("home");
        if(closingAt>0&&now-closingAt>closeDuration()){minecraft.gui.setScreen(null);if(fromHand)PhoneHandMode.refreshLauncher();return;}
        if(closingAt==0&&hasMovingLeaf()&&hingeAt!=0&&!hingeMoving()){
            hingeAt=0;
            if(foldable==PhoneFold.DUO ? !handsetUnfolded : landscape||requestedLandscape)rebuildWidgets();
        }
        if(lockVisible()&&lockMode.equals("finger")&&now-biometricAt>280)unlock();
        if(homeGesture&&!minecraft.isWindowActive()){homeGesture=false;pressedHome=draggedHome="";pageFrom=0;rebuildWidgets();}
        if(!homeGesture&&pageAt>0&&now-pageAt>=300){pageFrom=0;previousHome=-1;}
        if (homeGesture) startHomeDrag(now);
        if(app.equals("home")&&!draggedHome.isEmpty()&&homePointerY>=top+74&&System.currentTimeMillis()-homeEdgeAt>650){
            if(homePointerX<left+18&&launcherGrid().view(homeGroup)>0)turnHome(-1);
            else if(homePointerX>left+pw-18)turnHome(1);
        }
        if(!installing.isEmpty()&&++installTicks>=40){theme.installed.add(installing);theme.save();installing="";if(app.equals("market")||app.equals("home"))rebuildWidgets();}
        if(doomMouse&&(!minecraft.isWindowActive()||!comms.phase().equals("idle")))doomCapture(false);
        if(doom!=null&&!comms.phase().equals("idle"))doom.releaseKeys();
        if(webOpen()&&browser.takeHomeChanged())rebuildWidgets();
        if(webOpen()&&browserAddress!=null&&!browserAddress.isFocused()&&!browserAddress.getValue().equals(browser.url())){browserAddress.setValue(browser.url());browserAddress.moveCursorToStart(false);}
        if(gameOpen()&&comms.phase().equals("idle")){
            if(game.kind==PhoneGame.Kind.DINO&&!minecraft.isWindowActive()){
                game.dino.releaseJump();
                game.dino.duck(false);
                game.paused=true;
            }
            if(race==null) game.tick();
            else { race.tick(); arcadeEnd(); }
            if(gameDialogState!=(game.over?2:game.paused?1:0)){arcadeInput.cancel();blockDragging=false;rebuildWidgets();}
            String id=app.equals("game_dino")?"dino_obstacles":app.substring(5);
            if(game.score>theme.records.getOrDefault(id,0)){theme.records.put(id,game.score);theme.save();}
        }

        if(minecraft.player==null||!minecraft.player.isAlive()||!(laptopFrame!=null?framedLaptopAvailable():PhoneCallView.phoneGui()||PhoneHandMode.raised()&&!PhoneHandMode.findPhone(minecraft).isEmpty()||PhoneClient.isPhone(minecraft.player.getMainHandItem())||PhoneClient.isPhone(minecraft.player.getOffhandItem()))){onClose();return;}

        if(historyLoading&&System.currentTimeMillis()-historyRequest>5000)historyLoading=false;
        if(app.equals("max")&&conversation()&&chatTarget>=scrollLimit-8&&historyMore.getOrDefault(contact,true))older();
        if((app.equals("spyowners")||app.equals("spychats"))&&spyLoading&&System.currentTimeMillis()-spyRequestAt>1500)spyRefresh();
        if(app.equals("spychat")){
            if(spyLoading&&System.currentTimeMillis()-spyRequestAt>5000)spyLoading=false;
            if(!spyLoading&&spyMore&&chatTarget>0&&chatTarget>=scrollLimit-8){spyLoading=true;spyRequestAt=System.currentTimeMillis();request("spyolder","",PhoneData.cursor(spyMessages.getFirst()),0);}
            else if(ticks%40==20)spyRefresh();
        }
        if(++ticks%40==0)request("sync","","",0);
    }
    private void text(GuiGraphicsExtractor g,String s,int x,int y,int color){PhoneTypography.draw(g,font,PhoneTheme.label(s),x,y,color);}
    private void center(GuiGraphicsExtractor g,String s,int y,int color){var label=PhoneTheme.label(s);PhoneTypography.draw(g,font,label,left+(pw-font.width(label))/2,y,color);}
    private void large(GuiGraphicsExtractor g,String s,int x,int y,float scale,int color){g.pose().pushMatrix();g.pose().translate(x,y);g.pose().scale(scale,scale);text(g,s,0,0,color);g.pose().popMatrix();}
    private String name(){return data.contacts().stream().filter(c->c.id().equals(contact)).map(PhoneData.Contact::name).findFirst().orElse("Диалог");}
    private int screenRadius() {return mi9t()?23:foldable==null?PhoneStyle.screenRadius(theme.device):foldable.radius;}
    private int handsetPaint() {return 0xff000000|java.util.Objects.requireNonNullElse(PhoneClient.modelColor(),foldable.trim);}
    private void wallpaper(GuiGraphicsExtractor g){
        if(handDisplay)PhoneWallpapers.foldable(g,theme,left,top,pw,ph,0);
        else if(foldable==null)PhoneWallpapers.draw(g,theme,left,top,pw,ph);
        else PhoneWallpapers.foldable(g,theme,left,top,pw,ph,screenRadius());
    }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial){}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial){
        if (PhoneHandDisplay.active()) return;
        if(doomFullscreen&&app.equals("doom")){doomFullscreenRender(g,mx,my,partial);return;}
        desktopMouseX=localX(mx,my);desktopMouseY=localY(mx,my);
        g.fill(0,0,width,height,0x77000000);
        foldButtonDraw(g,mx,my);
        if(foldable!=null&&closingAt==0&&opening()>=.99f&&!hingeMoving()&&!doomMouseCaptured()){
            int xx=hingeButtonX(),yy=hingeButtonY(),w=hingeButtonWidth();
            PhoneButton.rounded(g,xx,yy,w,30,7,hingeButtonHit(mx,my)?0xff465268:0xff252a32);
            PhoneTypography.centered(g,font,handsetUnfolded?"Сложить":"Разложить",xx+w/2,yy+10,10,w-6,0xfff0f3f7);
        }
        g.pose().pushMatrix();g.pose().translate(width/2f,height/2f-hardwareOffset()*phoneScale());g.pose().scale(phoneScale(),phoneScale());g.pose().rotate(contentAngle());g.pose().translate(laptop?-desktopLeft()-380:-left-pw/2f,laptop?-desktopTop()-desktopCenterY():-top-ph/2f);
        float enter=opening(),exit=closingAt==0?0:PhoneLock.ease((System.currentTimeMillis()-closingAt)/(double)closeDuration());
        float shellScale=hardware!=null||foldable==PhoneFold.FLIP?1:1-.075f*(1-enter);
        float retract=exit;
        if(closingAt!=0&&closingHinge>0){
            double closing=(System.currentTimeMillis()-closingAt)/(double)closeDuration();
            double foldFraction=foldBeforeRetractFraction();
            retract=PhoneLock.ease((closing-foldFraction)/(1-foldFraction));
        }
        g.pose().translate(left+pw/2f,top+ph/2f+(hardware!=null?0:(1-enter)*52+retract*(ph+top+30)));
        g.pose().scale(shellScale,shellScale);g.pose().translate(-left-pw/2f,-top-ph/2f);
        if(System.currentTimeMillis()<PhoneClient.vibrationUntil)g.pose().translate((float)Math.sin(System.currentTimeMillis()/22.0)*0.7f,0);

        if(hardware!=null){hardware.draw(g,desktopLeft(),desktopTop()+479,casing());g.nextStratum();
            if(lidProgress()<.999f){LaptopLid.draw(g,desktopLeft(),desktopTop()+475,lidProgress(),casing(),closingAt==0,laptopExpanded());if(closingAt==0){
                var state=new net.minecraft.client.renderer.state.gui.GuiRenderState();
                var screenGraphics=new GuiGraphicsExtractor(minecraft,state,-10000,-10000);
                int ax=left,ay=top,aw=pw,ah=ph;desktopBounds();
                if(windowsDesktop()){desktopRender(screenGraphics);desktopTaskbar(screenGraphics);}else tabletRender(screenGraphics);
                left=ax;top=ay;pw=aw;ph=ah;
                LaptopLid.screen(g,state,desktopLeft(),desktopTop(),lidProgress(),laptopExpanded());
            }g.pose().popMatrix();return;}
            g.pose().pushMatrix();}
        if(foldable!=null){
            float hinge=handsetHinge();
            if(foldable==PhoneFold.FLIP&&hinge<1){
                renderFlip(g,partial,hinge);
                g.pose().popMatrix();
                return;
            }
            if(foldable==PhoneFold.DUO&&pw==foldable.openWidth&&hinge<1){
                renderDuo(g,partial,hinge);
                g.pose().popMatrix();
                return;
            }
            float displayWidth=foldable.displayWidth(hinge);
            if(displayWidth!=pw&&!hasMovingLeaf()){
                float cx=left+pw/2f,cy=top+ph/2f;
                g.pose().translate(cx,cy);
                g.pose().scale(displayWidth/pw,1);
                g.pose().translate(-cx,-cy);
            }
            FoldableShell.bezel(g,left,top,pw,ph,foldable.radius,handsetPaint(),hinge==0&&foldable!=PhoneFold.FLIP);
        }
        renderPhoneFace(g,mx,my,partial,true);
        drawMiPopup(g);
        g.pose().popMatrix();
    }

    float callAspect() {
        return pw > 280 ? 236f / 440f : (pw - 8f) / (ph - 50);
    }

    private void drawMiPopup(GuiGraphicsExtractor g) {
        if (!mi9t()) return;
        float extension = com.createfly.vaporworks.clientonly.CallHandsetVisual.extension(true);
        int height = Math.round(19 * extension);
        if (height <= 0) return;
        int x = left + pw / 5, y = top - height;
        PhoneButton.rounded(g, x, y, 35, height + 1, 3, 0xff252936);
        if (height > 6) {
            PhoneButton.rounded(g, x + 8, y + 3, 15, Math.min(12, height - 4), 3, 0xff080b15);
            PhoneButton.rounded(g, x + 13, y + 5, 5, Math.min(5, height - 5), 2, 0xff465e83);
        }
    }

    private void renderFlip(GuiGraphicsExtractor g,float partial,float hinge){
        float projection=PhoneFold.leafProjection(hinge);
        int hingeX=left+pw/2,hingeY=top+ph/2;
        if(projection<=0){
            renderFlipExterior(g,hingeX,hingeY,-projection);
            return;
        }

        // Clip one continuous inner display at the hinge.
        if(landscape)g.enableScissor(left-5,top-5,hingeX+1,top+ph+5);
        else g.enableScissor(left-5,hingeY-1,left+pw+5,top+ph+5);
        renderInnerLeaf(g,partial,true);
        g.disableScissor();

        g.pose().pushMatrix();
        g.pose().translate(hingeX,hingeY);
        g.pose().scale(landscape?projection:1,landscape?1:projection);
        g.pose().translate(-hingeX,-hingeY);
        g.nextStratum();
        if(landscape)g.enableScissor(hingeX-1,top-5,left+pw+5,top+ph+5);
        else g.enableScissor(left-5,top-5,left+pw+5,hingeY+1);
        renderInnerLeaf(g,partial,false);
        g.nextStratum();
        int shade=Math.round(100*(1-projection))<<24;
        PhoneButton.rounded(g,left,top,pw,ph,foldable.radius,shade);
        g.disableScissor();
        g.pose().popMatrix();
    }

    private void renderFlipExterior(GuiGraphicsExtractor g,int hingeX,int hingeY,float projection){
        int width=foldable.closedWidth, height=PhoneFold.DISPLAY_HEIGHT/2;
        int casingHeight=height+10;
        g.pose().pushMatrix();
        g.pose().translate(hingeX,hingeY);
        if(landscape)g.pose().rotate((float)Math.PI/2);

        // Expose only the unlit housing beyond the turning cover.
        int exposedFrom=(int)Math.floor(casingHeight*projection);
        if(exposedFrom<casingHeight){
            g.enableScissor(-width/2-5,exposedFrom,width/2+5,casingHeight);
            FoldableShell.back(g,-width/2,5,width,height,foldable.radius,handsetPaint());
            g.disableScissor();
        }
        if(projection>0){
            g.nextStratum();
            g.pose().scale(1,projection);
            g.pose().translate(0,casingHeight/2f);
            String time=LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
            String call=comms.phase().equals("idle")?"":"Вызов";
            FoldableShell.cover(g,font,foldable,handsetPaint(),time,call);
        }
        g.pose().popMatrix();
    }

    private void renderInnerLeaf(GuiGraphicsExtractor g,float partial,boolean updateScroll){
        FoldableShell.bezel(g,left,top,pw,ph,foldable.radius,handsetPaint(),false);
        renderPhoneFace(g,-10000,-10000,partial,updateScroll);
    }

    private void renderDuo(GuiGraphicsExtractor g,float partial,float hinge){
        float projection=PhoneFold.leafProjection(hinge);
        int pivot=left+pw/2, half=pw/2;
        float exterior=Math.max(0,-projection);
        // Center the visible body and reconcile the cover and inner-screen widths.
        float bodyScale=(half+(foldable.closedWidth-half)*exterior)/half;
        g.pose().translate(pivot-(1-Math.max(0,projection))*half*bodyScale/2,0);
        g.pose().scale(bodyScale,1);
        g.pose().translate(-pivot,0);
        if(projection>0){
            g.enableScissor(pivot-1,top-5,left+pw+5,top+ph+5);
            renderInnerLeaf(g,partial,true);
            g.disableScissor();

            g.pose().pushMatrix();
            g.pose().translate(pivot,0);
            g.pose().scale(projection,1);
            g.pose().translate(-pivot,0);
            g.nextStratum();
            g.enableScissor(left-5,top-5,pivot+1,top+ph+5);
            renderInnerLeaf(g,partial,false);
            g.nextStratum();
            PhoneButton.rounded(g,left,top,pw,ph,foldable.radius,Math.round(100*(1-projection))<<24);
            g.disableScissor();
            g.pose().popMatrix();
        }else{
            float coverScale=exterior*half/foldable.closedWidth;
            int backEdge=pivot+half+5;
            int exposedFrom=pivot+(int)Math.floor(coverScale*(foldable.closedWidth+5));
            if(exterior<1 && exposedFrom<backEdge){
                g.enableScissor(exposedFrom,top-5,backEdge,top+ph+5);
                FoldableShell.back(g,pivot,top,half,ph,foldable.radius,handsetPaint());
                g.disableScissor();
            }
            if(exterior>0){
                g.nextStratum();
                g.pose().pushMatrix();
                g.pose().translate(pivot,0);
                g.pose().scale(coverScale,1);
                renderDuoCover(g);
                g.pose().popMatrix();
            }
        }

        // Show the thickness of the hinge as the moving half turns edge-on.
        int hingeWidth=Math.round(4*(1-Math.abs(projection)));
        if(hingeWidth>0){
            g.nextStratum();
            PhoneButton.rounded(g,pivot-hingeWidth/2,top+3,hingeWidth,ph-6,2,0xff263345);
            PhoneButton.rounded(g,pivot-hingeWidth/2,top+5,1,ph-10,0,0xff68788b);
        }
    }

    private void renderDuoCover(GuiGraphicsExtractor g){
        int oldLeft=left,oldWidth=pw;
        left=0;pw=foldable.closedWidth;
        try{
            FoldableShell.bezel(g,left,top,pw,ph,foldable.radius,handsetPaint(),true);
            PhoneButton.rounded(g,left,top,pw,ph,foldable.radius,theme.bg());
            wallpaper(g);
            if(lockVisible()){
                PhoneButton.rounded(g,left,top,pw,ph,foldable.radius,0x22060b20);
                lockRender(g);
            }
            PhoneStyle.clock(g,font,theme.device,LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),left+17,top+12,1,0xffffffff);
            PhoneIcons.battery(g,left+pw-67,top+10,Math.clamp(data.phoneEnergy(),0,100),0xffffffff);
            drawDuoCamera(g,true);
            signalIndicator(g,0xffffffff);
            PhoneButton.rounded(g,left+pw/2-23,top+ph-9,46,3,0xddffffff);
        }finally{
            left=oldLeft;pw=oldWidth;
        }
    }

    private void renderPhoneFace(GuiGraphicsExtractor g,int mx,int my,float partial,boolean updateScroll){
        if(windowsDesktop()&&!app.equals("home"))desktopBackdrop(g);
        if (handDisplay) g.fill(left,top,left+pw,top+ph,theme.bg());
        else if (melonPhone()) {
            var phone = PhoneHandset.local();
            int paint = Objects.requireNonNullElse(phone.color(), 0xffffff);
            int rim = Objects.requireNonNullElse(phone.caseColor(), 0x455b2b);
            PhoneMelonBezel.draw(g, left, top, pw, ph, paint, rim);
            PhoneButton.rounded(g, left - 2, top - 2, pw + 4, ph + 4, 11, 0xff141813);
        } else if (mi9t() || PhoneHandset.NOTHING.equals(theme.device)) {
            var handset = PhoneHandset.local();
            int paint = mi9t() ? Objects.requireNonNullElse(PhoneClient.modelColor(), 0x34363b)
                    : Objects.requireNonNullElse(handset.color(), PhoneHandset.NOTHING_GRAY);
            int rim = mi9t() ? paint : Objects.requireNonNullElse(handset.caseColor(), paint);
            PhoneButton.rounded(g, left - 5, top - 5, pw + 10, ph + 10, screenRadius() + 5, 0xff000000 | rim);
            PhoneButton.rounded(g, left - 3, top - 3, pw + 6, ph + 6, screenRadius() + 3, 0xff101218);
        } else if(laptop&&!app.equals("home"))PhoneButton.rounded(g,left-1,top-1,pw+2,ph+2,7,0xffb5bfcd);else if(laptop||!PhoneStyle.shellCoversDisplay(theme.device))PhoneButton.rounded(g,left-5,top-5,pw+10,ph+10,laptop?6:PhoneStyle.screenRadius(theme.device)+5,laptop?0xff343942:0xff000000|data.phoneColor());
        if (!handDisplay) PhoneButton.rounded(g,left,top,pw,ph,laptop?6:screenRadius(),theme.bg());
        if (theme.bricked && !laptop) {
            PhoneBootScreen.draw(g, font, theme, left, top, pw, ph, bootAt);
        } else {
            float openness = appOpenness(System.currentTimeMillis());
            if (zoomIcon != null && openness < 1 && !landscape && !lockVisible() && comms.phase().equals("idle")
                    && (!PhoneLauncherGrid.recent(zoomSlot) || launcherGrid().hasRecentDock())) {
                renderAppZoom(g, partial, updateScroll, zoomSlot, openness);
            } else {
                renderPhoneContent(g, mx, my, partial, updateScroll, true);
            }
        }
        shell(g);
        computerFinish(g);
    }

    private void renderAppZoom(GuiGraphicsExtractor g, float partial, boolean updateScroll, int slot, float openness) {
        var grid = launcherGrid();
        int iconSize = grid.tileSize(slot), iconX = grid.tileX(slot), iconY = grid.cellY(slot);
        float iconShift = !PhoneLauncherGrid.dock(slot) && appClosingAt == 0 ? pageShift() : 0;
        int x = Math.round(net.minecraft.util.Mth.lerp(openness, iconX + iconShift, left));
        int y = Math.round(net.minecraft.util.Mth.lerp(openness, iconY, top));
        int w = Math.round(net.minecraft.util.Mth.lerp(openness, iconSize, pw));
        int h = Math.round(net.minecraft.util.Mth.lerp(openness, iconSize, ph));
        int radius = Math.round(net.minecraft.util.Mth.lerp(openness, iconSize / 4f, screenRadius()));

        g.enableScissor(left, top, left + pw, top + ph);
        wallpaper(g);
        drawLauncherDecoration(g, grid);
        g.enableScissor(left + 4, grid.gridTop() - 4, left + pw - 4, grid.dotsY() - 6);
        float shift = pageShift();
        int view = grid.view(homeGroup), neighbor = neighborHome(grid, shift);
        renderHomePage(g, grid, view, shift, slot);
        if (Math.abs(shift) > .1f && neighbor >= 0 && neighbor <= grid.view(launcherLastGroup()) && neighbor != view) {
            renderHomePage(g, grid, neighbor, shift + (shift < 0 ? pw : -pw), -1);
        }
        g.disableScissor();
        drawHomeDock(g, grid, slot);
        g.nextStratum();
        int panelFill = theme.bg();
        float panelOpacity = PhoneLock.ease(openness / .26);
        PhoneButton.rounded(g, left, top, pw, ph, screenRadius(), Math.round(45 * openness) << 24);
        PhoneButton.rounded(g, x, y, w, h, radius, Math.round(255 * panelOpacity) << 24 | panelFill & 0x00ffffff);
        if (openness > .26f) {
            // Keep the text and artwork proportional while the clipping window grows from the square tile.
            float scale = w / (float) pw;
            g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
            g.pose().pushMatrix();
            g.pose().translate(x + w / 2f, y + h / 2f);
            g.pose().scale(scale, scale);
            g.pose().translate(-left - pw / 2f, -top - ph / 2f);
            renderPhoneContent(g, -10000, -10000, partial, updateScroll, false);
            g.pose().popMatrix();
            g.disableScissor();
            int veil = Math.round(255 * (1 - PhoneLock.ease((openness - .26f) / .52f)));
            if (veil > 0) {
                g.nextStratum();
                PhoneButton.rounded(g, x, y, w, h, radius, veil << 24 | panelFill & 0x00ffffff);
            }
        }
        float iconOpacity = 1 - PhoneLock.ease((openness - .05f) / .42f);
        if (iconOpacity > 0) {
            g.nextStratum();
            int size = Math.round(iconSize * (1 + openness * 1.6f));
            PhoneAppIcons.draw(g, PhoneButton.device, appIcon(zoomIcon), appColor(zoomIcon),
                    x + (w - size) / 2, y + (h - size) / 2, size, false, iconOpacity);
        }
        g.disableScissor();
        g.nextStratum();
        int launcherText = PhoneStyle.pixel(theme.device) ? PhoneWallpapers.foreground(theme) : -1;
        int fg = net.minecraft.util.ARGB.srgbLerp(openness, launcherText, theme.text());
        drawPhoneStatus(g, fg, net.minecraft.util.ARGB.srgbLerp(openness, 0xddffffff, theme.muted()));
        signalIndicator(g, fg);
        drawNotice(g);
    }

    private void drawLauncherDecoration(GuiGraphicsExtractor g, PhoneLauncherGrid grid) {
        PhoneStyle.homeChrome(g, font, theme, grid);
        float shift = pageShift();
        int view = grid.view(homeGroup), neighbor = neighborHome(grid, shift);
        g.enableScissor(left + 4, top + 32, left + pw - 4, grid.dockY() - 24);
        renderWidgetPage(g, grid, view, shift);
        if (Math.abs(shift) > .1f && neighbor >= 0 && neighbor <= grid.view(launcherLastGroup()) && neighbor != view) {
            renderWidgetPage(g, grid, neighbor, shift + (shift < 0 ? pw : -pw));
        }
        g.disableScissor();
        drawHomeDots(g, grid, view);
    }

    private void drawHomeDots(GuiGraphicsExtractor g, PhoneLauncherGrid grid, int view) {
        int views = Math.max(view, grid.view(launcherLastGroup())) + 1, visible = Math.min(7, views);
        int first = Math.clamp(view - 3, 0, views - visible);
        for (int i = 0; i < visible; i++) {
            boolean current = first + i == view;
            PhoneButton.circle(g, grid.left() + (grid.width() - visible * 10) / 2 + i * 10, grid.dotsY(),
                    current ? 5 : 4, current ? 0xffffffff : 0x70ffffff);
        }
    }

    private void drawHomeDock(GuiGraphicsExtractor g, PhoneLauncherGrid grid, int hiddenSlot) {
        for (String id : homeApps()) {
            Integer slot = theme.appSlots.get(id);
            if (slot == null || !PhoneHomeLayout.dock(slot) || id.equals(draggedHome) || slot == hiddenSlot) continue;
            drawLauncherIcon(g, grid, id, slot);
        }
        if (grid.hasRecentDock()) {
            for (int i = 0; i < recentDock.size(); i++) {
                int slot = PhoneLauncherGrid.recentSlot(i);
                if (slot != hiddenSlot) drawLauncherIcon(g, grid, recentDock.get(i), slot);
            }
        }
    }

    private void drawPhoneStatus(GuiGraphicsExtractor g, int fg, int bar) {
        if (laptop) return;
        PhoneStyle.clock(g,font,theme.device,LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),left+17,top+12,1f,fg);
        PhoneIcons.battery(g,left+pw-49,top+10,Math.clamp(100*data.phoneEnergy()/100,0,100),fg);
        g.pose().pushMatrix();g.pose().translate(left+pw/2f,top+ph/2f);if(landscape)g.pose().rotate((float)Math.PI/2);
        if(handDisplay||laptop||mi9t()){}
        else if(theme.device.equals("handset_013")){
            var face = PhoneModelDimensions.of(theme.device).display();
            int width = Math.round(2.15f * pw / (face.right() - face.left()));
            int height = Math.round(.41f * ph / (face.top() - face.bottom()));
            int y = -ph / 2;
            PhoneButton.rounded(g, -width / 2, y, width, height, 4, 0xff040609);
            g.fill(-width / 2, y, -width / 2 + width, y + 4, 0xff040609);
            PhoneButton.rounded(g, Math.round(width * .27f) - 2, y + height / 2 - 2, 4, 4, 2, 0xff172332);
        }
        else if(foldable==PhoneFold.DUO){
            g.pose().translate(-left-pw/2f,-top-ph/2f);
            drawDuoCamera(g,pw==foldable.closedWidth);
        }
        else if(usesRoundedHandset(theme.device))PhoneButton.rounded(g,-19,-211,38,12,6,0xff040509);
        else{
            PhoneButton.rounded(g,-5,-210,10,10,5,0xff08101c);
            PhoneButton.rounded(g,-3,-208,6,6,3,0xff15243a);
            PhoneButton.rounded(g,-2,-207,4,4,2,0xff07101a);
        }
        g.pose().popMatrix();
        drawClockIsland(g);
        if(watched)PhoneIcons.draw(g,"eye",left+pw/2-19,top+15,14,0xffff4d5f);
        PhoneButton.rounded(g, left + pw / 2 - 23, top + ph - 9, 46, 3, bar);
    }

    private void renderPhoneContent(GuiGraphicsExtractor g, int mx, int my, float partial, boolean updateScroll, boolean chrome) {
        boolean home=app.equals("home")&&comms.phase().equals("idle"),lock=lockVisible();
        if(laptop&&home){if(windowsDesktop())desktopRender(g);else tabletRender(g);super.extractRenderState(g,(int)localX(mx,my),(int)localY(mx,my),partial);return;}
        if(home||lock)wallpaper(g);
        if(lock)PhoneButton.rounded(g,left,top,pw,ph,screenRadius(),0x22060b20);
        int fg=home&&PhoneStyle.pixel(theme.device)?PhoneWallpapers.foreground(theme):home||lock?0xffffffff:theme.text(),muted=theme.muted();
        contentHits.clear();
        if (updateScroll) animateScroll();
        if (chrome) drawPhoneStatus(g, fg, home || lock ? 0xddffffff : theme.muted());
        if(comms.transfer()!=null&&!comms.transfer().isEmpty()){
            PhoneButton.rounded(g,left+12,top+ph-45,pw-24,24,8,theme.surface());
            PhoneTypography.centered(g,font,comms.transfer()+" · "+(comms.signal()==0?"нет сети":comms.progress()+"%"),left+pw/2,top+ph-39,10,pw-32,fg);
            int barX=left+20,barY=top+ph-24;g.fill(barX,barY,barX+(pw-40)*comms.progress()/100,barY+2,theme.accent());
        }
        if(laptop&&watched)PhoneIcons.draw(g,"eye",left+pw/2-19,top+15,14,0xffff4d5f);
        if(lock){lockRender(g);super.extractRenderState(g,(int)(localX(mx,my)),(int)(localY(mx,my)),partial);signalIndicator(g,fg);return;}
        g.enableScissor(left+4,top+(webOpen()?24:30),left+pw-4,top+ph-16);
        g.pose().pushMatrix();
        if (laptop) {
            long now = System.currentTimeMillis();
            float reveal = PhoneLock.ease((now - appAt) / 240.0);
            g.pose().translate(0, appClosingAt > 0 ? (float) Math.pow(Math.clamp((now - appClosingAt) / 260.0, 0, 1), 2) * ph : (1 - reveal) * 24);
        }
        int x=left+16,y=top+77,w=pw-32;
        String title=switch(app){case "solitaire"->"Косынка";case "durak"->"Дурак";case "four"->"4 в ряд";case BoardGameRelay.TIC_TAC_TOE,BoardGameRelay.BATTLESHIP,BoardGameRelay.CHESS,BoardGameRelay.COLOR_CARDS,BoardGameRelay.COURIER_RACE,BoardGameRelay.PET_ROOM->BoardGameRelay.title(app);case PocketPet.APP->PocketPet.TITLE;case "navigator"->railwayApp==null?"Навигатор":railwayApp.title();case "navstation"->"Станции";case "navroute"->"Маршрут";case "music"->"Музыка";case "browser"->appTitle("browser");case "neftgames"->"NeftGames";case "youtube"->"YouTube";case "tiktok"->"TikTok";case "doom"->"DOOM";case "market"->marketName();case "loot"->"Лутбокс";case "game_blockblast","game_tetris","game_snake","game_mines","game_2048","game_sudoku","game_dino","game_bird","game_bubbles","game_courier","twitch","kick"->appTitle(app);case "callmode"->"Позвонить";case "camera"->"Камера";case "round"->"Видеосообщение";case "facepreview"->"Face ID";case "home"->"";case "telegram"->"Telegram";case "vpn"->"Free VPN";case "spyowners"->"Просмотр переписок";case "spychats"->"Чаты пользователя";case "spychat"->"Просмотр чата";case "discs","discwrite","musicedit"->"Аудиофайлы";case "shop"->"Долберис";case "boombox"->"Бумбокс";case "boomboxskins"->"Оформления";case "elytra"->"Элитры";case "max"->contact.isEmpty()?"Макс":contact.startsWith("support:")?"Поддержка":name();case "phone"->"Телефон";case "numbers"->"Номера и организации";case "organization"->"Организация";case "contacts"->"Контакты";case "contactrequests"->"Обмен контактами";case "security"->"Экран блокировки";case "pinsetup"->"Новый PIN";case "strapcolor"->"Цвет ремня";case "accent"->"Цвет интерфейса";case "foxcalls"->"Звонки SVC";case "callstandard"->"Система звонков";case "updates"->"Обновления";case "changelog"->"Что нового";case "relaysettings"->"Сервис MAX";case "firmware"->"Прошивка";case "settings"->"Настройки";case "clock"->"Часы";case "tricks"->"Трюки";case "ideas"->"Идеи";case "appearance"->"Главный экран";case "widgets"->"Виджеты";case "sounds"->"Звуки и вибрация";case "wallpapers"->"Обои";case "groupcreate"->creatingChannel?"Новый канал":"Новая группа";case "groupinfo"->"Участники";case "style"->"Цвет корпуса";case "gallery","attach","photo"->"Галерея";case "video"->"Видео";case "photoshare"->"Отправить в MAX";case "about"->"Об устройстве";default->"Казино";};
        if(app.equals("max")&&contact.startsWith("support:"))text(g,font.plainSubstrByWidth(name().replace("Поддержка · ",""),pw-35),left+18,top+63,muted);
        if(app.equals("settings")){if(PhoneStyle.ios(theme.device))center(g,title,top+45,fg);else large(g,title,left+39,top+(PhoneStyle.pixel(theme.device)?49:PhoneStyle.settingsY(theme.device)-42),PhoneStyle.pixel(theme.device)?1.8f:2f,fg);}
        else if(comms.phase().equals("idle")&&!home&&!webApp(app))large(g,title,left+39,top+44,Math.min(landscape&&app.equals("doom")?1f:1.15f,(pw-55f)/Math.max(1,font.width(PhoneTheme.label(title)))),fg);
        if(!comms.phase().equals("idle")){
            if(comms.phase().equals("active")&&VoiceBridgeCalls.peerCamera()){
                PhoneCallView.drawCall(g,left+4,top+33,pw-8,ph-50);
                PhoneTypography.centered(g, font, PhoneCallView.phase(), left+pw/2, top+51, 10, pw-16, 0xffffffff);
            }else{
                PhoneButton.rounded(g,left+pw/2-36,top+ph/3-89,72,72,36,theme.accent());
                if(!PhoneAvatars.draw(g,comms.peer(),left+pw/2,top+ph/3-53,64))large(g,comms.name().isEmpty()?"?":comms.name().substring(0,1).toUpperCase(Locale.ROOT),left+pw/2-9,top+ph/3-69,2.4f,0xffffffff);
                PhoneTypography.centered(g, font, comms.name(), left+pw/2, top+ph/3, 10, pw-32, fg);
                center(g,switch(comms.phase()){
                    case "incoming"->VoiceBridgeCalls.video()?"Входящий видеозвонок":"Входящий аудиозвонок";
                    case "active"->(VoiceBridgeCalls.localCamera()?"Твоя камера включена":"Аудиозвонок")+" · "+PhoneCallView.phase();
                    default->"Вызов…";
                },top+ph/3+26,muted);
            }
            if(comms.phase().equals("incoming")){
                text(g,VoiceBridgeCalls.video()?"Только звук":"Принять",left+pw/2-68,top+ph-45,fg);text(g,"Отклонить",left+pw/2+21,top+ph-45,fg);
            }else if(comms.phase().equals("active")){
                text(g,PhoneClient.callMicrophoneMuted?"Микрофон выкл.":"Микрофон",left+17,top+ph-109,fg);
                text(g,PhoneClient.callSpeakerMuted?"Звук выкл.":"Звук",left+pw-81,top+ph-109,fg);
                if(VoiceBridgeCalls.canToggleCamera())center(g,"Камера",top+ph-109,fg);
            }


        }else switch(app){
            case "camera" -> {if(worldPhoto!=null)renderWorldPhoto(g);}
            case "telegram" -> {
                PhoneButton.rounded(g,left+pw/2-30,y+30,60,60,18,0xff299ed8);PhoneIcons.draw(g,"telegram",left+pw/2,y+60,40,0xffffffff);
                center(g,telegramNotice?"Заблокировано РКН":"Подключение…",y+119,fg);
                if(telegramNotice){center(g,"Подключение недоступно",y+143,muted);center(g,"Может, поможет VPN?",y+175,muted);}
            }
            case "vpn" -> {
                PhoneButton.rounded(g,left+pw/2-30,y+12,60,60,18,0xff36ae98);PhoneIcons.draw(g,"vpn",left+pw/2,y+42,38,0xffffffff);
                center(g,vpnConnecting?"Подключение"+".".repeat(ticks/10%4):"Бесплатный VPN",y+96,fg);
                center(g,vpnConnecting?"Ищем свободный сервер…":"Безлимитно. Почти.",y+119,muted);
                if(vpnConnecting){
                    boolean max=vpnMaxBanner();int by=y+140;
                    int banner=max?0xff315bdd:0xff7838bd;
                    PhoneButton.rounded(g,x,by,w,132,16,banner);
                    text(g,"РЕКЛАМА · "+(max?"1 / 2":"2 / 2"),x+12,by+10,0xffe3ddff);
                    PhoneButton.rounded(g,x+w/2-25,by+27,50,50,15,max?0xff5578ec:0xffa26be6);
                    PhoneIcons.draw(g,max?"max":"casino",x+w/2,by+52,36,0xffffffff);
                    center(g,max?"МАКС":"КАЗИНО В ТЕЛЕФОНЕ",by+85,0xffffffff);
                    center(g,max?"Общайся. Звони. Будь рядом.":"Крути барабаны. Лови удачу!",by+101,0xffeee8ff);
                    center(g,max?"Открыть Макс  →":"Играть  →",by+117,0xffffffff);
                }
            }
            case "solitaire","durak" -> cardsRender(g);
            case "four" -> fourRender(g,x,y,w);
            case BoardGameRelay.TIC_TAC_TOE, BoardGameRelay.BATTLESHIP, BoardGameRelay.CHESS, BoardGameRelay.COLOR_CARDS, BoardGameRelay.COURIER_RACE, BoardGameRelay.PET_ROOM -> tableRender(g,y,w,localX(mx,my),localY(mx,my));
            case PocketPet.APP -> petRender(g,x,y,w);
            case "navigator","navstation","navroute" -> {if(app.equals("navigator")&&railwayApp!=null)railwayApp.extractRenderState(g);else navigationRender(g,fg,muted);}
            case "spyowners","spychats" -> renderContacts(g,fg,muted);
            case "spychat" -> renderChat(g,fg,muted);
            case "round" -> {
                int xx=left+(pw-160)/2,yy=top+102;
                if(roundView.ready()){
                    long elapsed=roundStarted==0?0:System.currentTimeMillis()-roundStarted;
                    if(mediaSound!=null)elapsed=mediaSound.getMicrosecondPosition()/1000;
                    roundView.draw(g,xx,yy,160,elapsed);
                }else if(worldPhoto!=null){
                    worldPhoto.drawRound(g,xx,yy,160);
                    if(worldPhoto.recordingRound())PhoneTypography.centered(g,font,"● Запись",left+pw/2,yy+163,11,pw-40,0xffff7289);
                }else center(g,"Кружок недоступен",top+170,muted);
            }
            case "facepreview" -> {
                int xx=left+(pw-170)/2,yy=top+104;
                PhoneButton.rounded(g,xx,yy,170,170,12,theme.card());
                if(!cameraPreview.draw(g,camera,xx,yy,170,false)){
                    String hint=camera!=null&&camera.error()!=null?camera.error():cameraHint;
                    if(hint.isEmpty())hint=System.currentTimeMillis()-cameraStarted>2200?"Webcam не передаёт кадры":"Подключение камеры…";
                    PhoneTypography.centered(g,font,hint,left+pw/2,yy+78,11,160,muted);
                }
                if(faceScanAt!=0){
                    float progress=Math.clamp((System.currentTimeMillis()-faceScanAt)/1500f,0,1);
                    int line=yy+12+Math.round(progress*146);
                    PhoneButton.rounded(g,xx+10,line,150,2,1,0xff8df5d1);
                    center(g,"Сканирование…",yy+186,fg);
                }else if(theme.facePreviewRegistered)center(g,"Face ID зарегистрирован",yy+186,fg);
            }
            case "wallpapers" -> {
                center(g,theme.customWallpaper.isEmpty()?(theme.wallpaper+1)+" / "+PhoneWallpapers.COUNT:"Свои обои",y+9,fg);
                PhoneWallpapers.draw(g,theme,left+pw/2-31,y+35,62,115);
                if (!handDisplay) text(g,"Или перетащите PNG / JPG",x,y+191,muted);
                PhoneButton.rounded(g,x,y+211,w,32,theme.card());
            }
            case "groupcreate" -> {PhoneButton.rounded(g,x,y-4,w,29,theme.card());renderContacts(g,fg,muted);}
            case "groupinfo" -> {
                var group=groups.get(contact);if(group!=null){
                    int a=viewportTop(),b=viewportBottom(),height=group.members().size()*44;
                    scrollLimit=Math.max(0,height-(b-a));contactTarget=Math.clamp(contactTarget,0,scrollLimit);contactScroll=Math.clamp(contactScroll,0,scrollLimit);
                    g.enableScissor(x,a,x+w,b);
                    for(int i=0;i<group.members().size();i++){
                        String id=group.members().get(i);int yy=a+i*44-(int)contactScroll;if(yy+44<a||yy>=b)continue;
                        String member=id.equals(data.self())?"Вы":data.contacts().stream().filter(c->c.id().equals(id)).map(PhoneData.Contact::name).findFirst().orElse("Участник");
                        text(g,font.plainSubstrByWidth(member,w),x,yy+4,fg);
                        String role=id.equals(group.owner())?"Владелец":group.admins().contains(id)?"Администратор":group.channel()?"Подписчик":"Участник";
                        boolean editable=group.channel()&&group.owner().equals(data.self())&&!id.equals(data.self());
                        text(g,role,x,yy+20,muted);
                        if(editable){if(rowFocused(id)) PhoneButton.focusRing(g,x,yy,w,42,0xffd5e5ff);boolean admin=group.admins().contains(id);text(g,admin?"Снять":"Назначить",x+w-78,yy+20,theme.accentText());
                            contentHits.add(new Hit(x,Math.max(a,yy),w,Math.min(b,yy+44)-Math.max(a,yy),()->request("channeladmin",contact,id,admin?0:1)));}
                    }
                    g.disableScissor();scrollbar(g,height,false);
                }
            }
            case "discs" -> {try{if(MusicLibrary.local().tracks().isEmpty()){text(g,"Пока нет треков",x,y+24,muted);text(g,"Нажмите +, чтобы добавить музыку",x,y+46,muted);}}catch(Exception ignored){}}
            case "discwrite" -> {
                text(g,"Название трека",x,y+32,muted);PhoneButton.rounded(g,x,y+48,w,30,theme.card());
                if(discFileMode){
                    text(g,"MP3 / WAV · до 80 МБ",x,y+87,muted);
                    if(discFile!=null)text(g,font.plainSubstrByWidth(discFile.getFileName().toString(),w),x,y+143,fg);
                    else if (!handDisplay) text(g,"Можно перетащить файл в окно",x,y+143,muted);
                }
                text(g,"Для текста: Исполнитель - Название",x,y+164,muted);
                String check=musicImportStatus.isBlank()?(discName!=null&&discName.getValue().equals(discLyricsName)&&!discLyricsName.isBlank()?discLyricsCheck():""):musicImportStatus;
                var lines=font.split(PhoneTheme.label(check),w);for(int n=0;n<Math.min(2,lines.size());n++)PhoneTypography.draw(g,font,lines.get(n),x,y+228+n*13,fg);
            }
            case "home" -> drawLauncherDecoration(g, launcherGrid());
            case "security" -> {
                PhoneButton.rounded(g,x,y,w,42,16,theme.card());
                if(PhoneStyle.hasFaceId(theme.device)||!theme.pinHash.isEmpty())
                    PhoneButton.rounded(g,x,y+54,w,44,16,theme.card());
                if(!theme.pinHash.isEmpty())PhoneButton.rounded(g,x,y+110,w,36,14,theme.card());
            }
            case "pinsetup" -> {
                center(g,"Придумайте PIN из 4 цифр",top+102,fg);
                for(int i=0;i<4;i++)PhoneButton.rounded(g,left+pw/2-28+i*17,top+151,7,7,4,i<pinDraft.length()?theme.accentText():theme.card());
            }
            case "shop" -> {}
            case "loot" -> {text(g,"Модели доступны через наковальню",x,y+20,fg);}
            case "browser","neftgames","youtube","tiktok","twitch","kick" -> {
                if(app.equals("browser"))PhoneButton.rounded(g,left+42,top+34,pw-84,26,13,theme.surface());
                else PhoneTypography.centered(g,font,appTitle(app),left+pw/2,top+42,10,pw-96,theme.text());
                if(browser!=null&&!browser.homePage())browser.draw(g,left+webLeft(),top+webTop(),webWidth(),webHeight());
                else{PhoneTypography.centered(g,font,"TurboMobile",left+pw/2,top+100,24,pw-32,theme.text());center(g,"Поиск и любимые сайты",top+130,theme.muted());}
                if(webMenu)PhoneButton.rounded(g,left+pw-166,top+66,150,canRotate()?116:89,12,theme.surface());
            }
            case "doom" -> {
                if(doom!=null){int availableH=ph-175,gameWidth=Math.min(w,availableH*4/3);doom.draw(g,left+(pw-gameWidth)/2,y+8,gameWidth);}
                if(doomControls)doomControls(g,x,top+76,Math.min(w,280));
                if(doomSettings){int panelWidth=Math.min(w,280);PhoneButton.rounded(g,x,top+76,panelWidth,134,8,theme.bg());}
            }
            case "game_blockblast","game_tetris","game_snake","game_mines","game_2048","game_sudoku","game_dino","game_bird","game_bubbles","game_courier" -> {
                int record = theme.records.getOrDefault(app.equals("game_dino") ? "dino_obstacles" : app.substring(5), 0);
                if (game != null && PhoneArcadeInput.supports(game)) {
                    var bounds = PhoneArcadeInput.bounds(left, top, pw, ph);
                    PhoneArcadeView.draw(g, game, bounds, record, race, orbOrbit, handDisplay);
                    PhoneGamesView.dialog(g, game, left+(pw-236)/2, top);
                } else if (game != null) {
                    int gameLeft = left + (pw - 236) / 2;
                    PhoneGamesView.draw(g, game, gameLeft, top, record, theme);
                    drawHandGameCell(g, gameLeft);
                }
            }
            case "sounds" -> {
                PhoneButton.rounded(g,x,y,w,116,16,theme.card());
                int hintY = handDisplay ? y + 230 : y + 208;
                text(g,"Рядом слышно: звонок — 12 м",x,hintY,muted);
                text(g,"Уведомление — 8 м · вибрация — 3 м",x,hintY+17,muted);
                if(data.soundMode()==2)text(g,"Без звука: все сигналы отключены",x,hintY+44,muted);
            }
            case "relaysettings" -> {
                if(Distribution.CURSEFORGE){
                    g.textWithWordWrap(font,Component.literal(Distribution.RELAY_CONSENT),x,y+4,w,fg);
                    text(g,RelayClient.displayStatus(),x,y+150,muted);
                    break;
                }
                PhoneButton.rounded(g,x,y+20,w,29,12,theme.card());
                PhoneButton.rounded(g,x,y+69,w,29,12,theme.card());
                text(g,"Адрес сервиса",x,y+4,muted);
                text(g,"Резервный адрес",x,y+53,muted);
                text(g,RelayClient.displayStatus(),x,y+255,fg);
                text(g,"Оба адреса ведут к одному MAX",x,y+277,muted);
            }
            case "about" -> {
                center(g,mi9t()?"Mi 9T Pro":deviceName(),y+12,fg);
                if (mi9t()) {
                    center(g, systemName(), y + 34, fg);
                    text(g, "Выдвижная фронтальная камера", x + 13, y + 90, fg);
                    break;
                }
                center(g,theme.device.equals("handset_002")?"Ультра Про Макс":systemName(),y+34,fg);
                if(theme.device.equals("handset_002"))center(g,"Супер Дупер",y+56,fg);
                PhoneButton.rounded(g,x,y+90,w,188,18,theme.card());
                text(g,"Память: 8 ТБ",x+13,y+106,fg);
                text(g,"Оперативная память: 128 ГБ",x+13,y+134,fg);
                text(g,"Камера: 1000 мегапикселей",x+13,y+162,fg);
                text(g,"Экран: 16K · 1000 Гц",x+13,y+190,fg);
                text(g,"Аккумулятор: 100 000 мА·ч",x+13,y+218,fg);
                text(g,"Процессор: 128 ядер",x+13,y+246,fg);
            }

            case "accent", "strapcolor", "style" -> {
                int fallback=app.equals("style")?data.phoneColor():app.equals("strapcolor")?PhoneClient.strapColor():theme.accentColor;
                int chosen=selectedColor();
                PhoneColorWheel.draw(g,x+w/2,y+119,64,chosen<0?fallback:chosen);
                text(g,"Красный       Зелёный       Синий",x,y+205,muted);
                for(int i=0;i<3;i++)PhoneButton.rounded(g,x+i*w/3,y+219,w/3-5,29,7,theme.surface());
                PhoneButton.rounded(g,x,y+258,w,15,7,0xff000000|(chosen<0?fallback:chosen));
            }
            case "music" -> {PhoneButton.rounded(g,x,y,w,64,theme.card());
                PhoneMarquee.draw(g,BoomboxAudio.title.isBlank()?"Локальная музыка":BoomboxAudio.title,x+12,y+12,w-24,fg);
                text(g,BoomboxAudio.time()+" · "+Math.round(BoomboxAudio.volume*100)+"%",x+12,y+32,fg);
                text(g,font.plainSubstrByWidth(BoomboxAudio.status,w-24),x+12,y+47,muted);}
            case "boomboxskins" -> {text(g,"Оформление вашего бумбокса",x,y,muted);}
            case "boombox" -> {
                PhoneButton.rounded(g,x,y,w,115,theme.card());
                large(g,"Бумбокс",x+14,y+18,1.8f,fg);
                text(g,"Музыка всегда с вами",x+14,y+51,muted);
                text(g,""+boomboxPrice()+" модсов",x+14,y+81,fg);
                text(g,"ПКМ — вставить диск / вкл.",x,y+130,fg);
                text(g,"Пластинка — во второй руке",x,y+148,muted);
                text(g,"Shift + ПКМ — извлечь диск",x,y+173,fg);
                text(g,"Уберите из рук — на плечо",x,y+195,fg);
                text(g,"Shift + ПКМ по блоку — поставить",x,y+217,muted);
                text(g,"Управление: приложение «Музыка»",x,y+239,muted);
            }
            case "elytra" -> {
                long seconds=Math.max(0,(data.elytraUntil()-System.currentTimeMillis())/1000);
                PhoneButton.rounded(g,x,y,w,122,theme.card());
                PhoneButton.rounded(g,x+12,y+12,36,36,theme.accent());PhoneIcons.draw(g,"elytra",x+30,y+30,0xffffffff);
                text(g,"Свобода полёта",x+58,y+17,fg);text(g,"Доступ на "+subscriptionTerm(),x+58,y+33,muted);
                large(g,subscriptionTerm(),x+14,y+66,2.1f,fg);
                text(g,data.elytraPrice()+" модсов",x+112,y+83,fg);
                PhoneButton.rounded(g,x,y+134,w,60,theme.card());
                text(g,seconds>0?"Подписка активна":"Подписка не подключена",x+13,y+147,seconds>0?0xff65ce9b:fg);
                text(g,seconds>0?"Осталось "+seconds/3600+" ч "+seconds%3600/60+" мин":"Начните летать после покупки",x+13,y+165,muted);
                text(g,"Баланс KPKH Buyer",x+2,y+214,muted);
                text(g,(data.buyerBalance()<0?"Недоступен":String.format(Locale.ROOT,"%.2f модсов",data.buyerBalance())),x+2,y+231,fg);
                if(!data.elytraAvailable())text(g,data.buyerBalance()<0?"Оплата временно недоступна":"Elytra Control не загружен",x+2,y+257,muted);
                else if(data.buyerBalance()<data.elytraPrice())text(g,"Недостаточно модсов для продления",x+2,y+257,muted);
            }
            case "casino" -> {
                PhoneCasinoView.draw(g,x,y,w,spinStart,reels,SYMBOLS,spinStart==0?data.coins():spinBalance,spinStart==0||System.currentTimeMillis()-spinStart>=4300?data.coins():spinSettled,spinWon);
            }
            case "phone","contacts" -> renderContacts(g,fg,muted);
            case "max" -> {if(contact.isEmpty())renderContacts(g,fg,muted);else renderChat(g,fg,muted);}
            case "markup" -> {
                if (markup != null) {
                    var canvas = markupCanvas();
                    markup.draw(g, canvas);
                    if (handDisplay && getFocused() == markupKeyboard) {
                        int px = canvas.x() + (markupX < 0 ? canvas.w() / 2 : markupX);
                        int py = canvas.y() + (markupY < 0 ? canvas.h() / 2 : markupY);
                        g.fill(px - 4, py, px + 5, py + 1, 0xffffffff);
                        g.fill(px, py - 4, px + 1, py + 5, 0xffffffff);
                        center(g, "Стрелки · двигать   Enter · перо", top + ph - 124, muted);
                    }
                }
            }
            case "clock" -> {
                center(g,"Таймер",y+13,muted);
                large(g,clock.timerText(),left+pw/2-font.width(PhoneTheme.label(clock.timerText())),y+38,2,fg);
                center(g,"Секундомер",y+161,muted);
                large(g,clock.stopwatchText(),left+pw/2-font.width(PhoneTheme.label(clock.stopwatchText())),y+187,2,fg);
            }
            case "ideas" -> {
                int yy = switch (ideaView) {
                    case WRITE -> y + 126;
                    case LIST -> y + 35;
                    case THREAD -> PhoneIdeas.discussion() == null ? y + 35 : top + ph - 107;
                };
                if (ideaView == IdeaView.LIST && PhoneIdeas.page().topics().isEmpty() && PhoneIdeas.message().isEmpty())
                    center(g, "Предложений пока нет", y + 63, muted);
                for (var line : font.split(PhoneTheme.label(PhoneIdeas.message()),w)) {
                    PhoneTypography.draw(g,font,line,x,yy,fg);
                    yy += 13;
                    if (ideaView == IdeaView.THREAD && yy >= top + ph - 92) break;
                }
            }
            case "gallery","attach" -> {if(PhonePictureView.files().isEmpty()&&PhoneVideoView.files().isEmpty())text(g,"Фото и видео пока нет",x,y,muted);}
            case "video" -> videoView.draw(g,x,y,w,Math.max(30,ph-249),theme);
            case "photo" -> {
                boolean local=PhonePictureView.files().contains(picture);
                PhonePictureView.draw(g,font,picture,x,y,w,Math.max(30,ph-(photoRecipient.isEmpty()&&!local?177:225)));
                if(!photoRecipient.isEmpty())data.contacts().stream().filter(c->c.id().equals(photoRecipient)).findFirst()
                        .ifPresent(c->center(g,font.plainSubstrByWidth(c.name(),w-8),top+ph-114,muted));
            }
        }
        if(watched&&app.equals("max")&&comms.phase().equals("idle")){
            PhoneButton.rounded(g,x,top+69,w,25,8,0xff452631);PhoneIcons.draw(g,"eye",x+12,top+81,16,0xffff4d5f);
            var label=PhoneTheme.label("Вашу переписку читает майор");float scale=Math.min(1f,(w-30f)/font.width(label));
            g.pose().pushMatrix();g.pose().translate(x+25,top+78);g.pose().scale(scale,scale);PhoneTypography.draw(g,font,label,0,0,0xffffc3c9);g.pose().popMatrix();
        }
        if(home){
            var grid = launcherGrid();
            float shift = pageShift();
            g.enableScissor(left + 4, grid.gridTop() - 4, left + pw - 4, grid.dotsY() - 6);
            if (Math.abs(shift) > .1f) {
                int neighbor = neighborHome(grid, shift);
                if (neighbor >= 0 && neighbor <= grid.view(launcherLastGroup()) && neighbor != grid.view(homeGroup)) {
                    renderHomePage(g, grid, neighbor, shift + (shift < 0 ? pw : -pw), -1);
                }
            }
            g.pose().pushMatrix();g.pose().translate(shift,0);super.extractRenderState(g,(int)(localX(mx,my)),(int)(localY(mx,my)),partial);g.pose().popMatrix();g.disableScissor();
            drawHomeDock(g, grid, -1);
        }else {if(webOpen()||app.equals("doom")){g.disableScissor();g.enableScissor(left+4,top+4,left+pw-4,top+ph-4);}super.extractRenderState(g,(int)(localX(mx,my)),(int)(localY(mx,my)),partial);}
        if(handDisplay && !homeMenu && getFocused() instanceof AbstractWidget widget
                && widget.active && widget.visible && widget != arcadeKeyboard && widget!=contactNavigation
                && !(widget instanceof PhoneScrollList) && !(widget instanceof PhoneGallery)) {
            PhoneButton.focusRing(g,widget.getX(),widget.getY(),widget.getWidth(),widget.getHeight(),0xffd5e5ff);
        }
        if (app.equals("home") && !draggedHome.isEmpty()) {
            int hx = (int) homePointerX, hy = (int) homePointerY;
            var widget = homeWidget(draggedHome);
            if (widget != null) {
                var grid = launcherGrid();
                var target = widgetDrop(grid, homePointerX, homePointerY);
                int widgetWidth = grid.widgetWidth(), widgetHeight = grid.widgetHeight();
                int color = widgetFits(widget, target, theme.homeWidgets) ? 0x6050ba89 : 0x60d75465;
                PhoneButton.rounded(g, grid.widgetX(target.group()), grid.widgetY(target.row()),
                        widgetWidth, widgetHeight, 12, color);
                PhoneStyle.widget(g, font, theme, widget.kind, hx - widgetWidth / 2, hy - widgetHeight / 2,
                        widgetWidth, widgetHeight);
            } else {
                PhoneButton.appTile(g, appIcon(draggedHome), appColor(draggedHome), hx - 23, hy - 23, 46, false);
            }
        }
        if(home&&!draggedHome.isEmpty()&&removableHome()){
            boolean over=homeRemoveTarget(homePointerX,homePointerY);
            PhoneButton.rounded(g,left+44,top+35,pw-88,34,12,over?0xffb6404d:0xee363b40);
            PhoneTypography.centered(g,font,"Удалить",left+pw/2,top+45,14,pw-100,0xffffffff);
        }
        if(home&&homeMenu){
            PhoneButton.rounded(g,homeMenuX,homeMenuY+2,164,76,12,0x55000000);
            PhoneButton.rounded(g,homeMenuX,homeMenuY,164,76,12,theme.surface());
            double px=localX(mx,my),py=localY(mx,my);
            for(int i=0;i<2;i++){
                if(px>=homeMenuX+4&&px<homeMenuX+160&&py>=homeMenuY+4+i*34&&py<homeMenuY+38+i*34)
                    PhoneButton.rounded(g,homeMenuX+4,homeMenuY+4+i*34,156,34,8,0x224f8f88);
                text(g,i==0?"Добавить виджет":"Изменить обои",homeMenuX+13,homeMenuY+17+i*34,theme.text());
                if (handDisplay && getFocused() instanceof AbstractWidget widget && widget.getY() == homeMenuY+4+i*34)
                    PhoneButton.focusRing(g,homeMenuX+4,homeMenuY+4+i*34,156,34,0xffd5e5ff);
            }
        }
        if(solitaireDragging&&selectedColumn!=-2&&Math.hypot(solitaireX-solitaireDownX,solitaireY-solitaireDownY)>5){var from=selectedColumn<0?solitaire.waste:solitaire.columns.get(selectedColumn);if(selectedIndex<from.size())drawCard(g,from.get(selectedIndex),(int)solitaireX-12,(int)solitaireY-8,25,38,true);}
        if(blockDragging&&gameOpen()){
            var shape=game.tray[game.selected];if(shape!=null){int c=PhoneGamesView.cell(game);int ox=(int)blockX-shape[0].length*c/2,oy=(int)blockY-shape.length*c/2;for(int j=0;j<shape.length;j++)for(int i=0;i<shape[j].length;i++)if(shape[j][i]!=0)PhoneButton.rounded(g,ox+i*c+1,oy+j*c+1,c-2,c-2,3,(PhoneGamesView.blockColor(game.selected+1)&0xffffff)|0xdd000000);}
        }
        if(System.currentTimeMillis()<statusUntil){
            var lines=font.split(PhoneTheme.label(status),w-(controlHint?40:24));int count=Math.min(controlHint?9:4,lines.size()),h=18+count*12,yy=top+(controlHint?74:35);
            g.pose().pushMatrix();g.pose().translate((float)statusDx,(float)Math.min(0,statusDy));
            PhoneButton.rounded(g,x,yy+2,w,h,0x33000000);PhoneButton.rounded(g,x,yy,w,h,theme.surface());
            for(int i=0;i<count;i++)PhoneTypography.draw(g,font,lines.get(i),x+12,yy+10+i*12,0xffffffff);
            if(controlHint)text(g,"×",x+w-17,yy+10,0xffffffff);g.pose().popMatrix();
        }
        g.disableScissor();g.pose().popMatrix();
        if (chrome) { signalIndicator(g, fg); drawNotice(g); }
    }

    private List<String> tabletApps(){var result=new LinkedHashSet<String>(List.of("browser","max","music","gallery","settings","market","contacts","youtube","shop"));result.addAll(homeApps());return List.copyOf(result);}
    private void tabletWidgets(){var apps=tabletApps();for(int i=0;i<Math.min(18,apps.size());i++){String id=apps.get(i);button(appTitle(id),left+38+(i%6)*116,top+142+(i/6)*82,104,74,()->launchApp(id)).hitOnly();}}
    private void tabletRender(GuiGraphicsExtractor g){PhoneWallpapers.draw(g,theme,left,top,pw,ph);PhoneTypography.left(g,font,LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),left+40,top+48,36,250,0xffffffff);PhoneTypography.left(g,font,computer.brand()+" · Android",left+42,top+101,11,350,0xffe8edf8);var apps=tabletApps();for(int i=0;i<Math.min(18,apps.size());i++){String id=apps.get(i);int x=left+38+(i%6)*116,y=top+142+(i/6)*82;PhoneButton.appTile(g,appIcon(id),appColor(id),x+32,y,40,false);desktopText(g,appTitle(id),x,y+51,104,9,0xffffffff);}}

    private List<String> desktopIcons(){
        if(theme.desktopSlots==null){theme.desktopSlots=new LinkedHashMap<>();var defaults=new ArrayList<String>(List.of("max","browser","music","gallery","settings","market","shop"));if(theme.installed.contains("doom"))defaults.add("doom");for(int i=0;i<defaults.size();i++)theme.desktopSlots.put(defaults.get(i),i);theme.save();}
        return theme.desktopSlots.keySet().stream().filter(id->(CORE_IDS.contains(id)||DOWNLOADS.contains(id))&&(!id.equals("doom")||theme.installed.contains("doom"))).toList();
    }
    private String desktopDragged="";private boolean desktopMoved;private double desktopDownX,desktopDownY,desktopDragX,desktopDragY;
    private int desktopSlot(String id){return Math.clamp(theme.desktopSlots.getOrDefault(id,0),0,54);}
    private boolean desktopPress(double x,double y,int button){
        if(button!=0)return false;
        var apps=laptopStart?desktopEntries():desktopIcons();int limit=laptopStart?Math.min(apps.size(),laptopAllApps||!laptopSearch.isBlank()?30:18):apps.size();
        for(int i=0;i<limit;i++){String id=apps.get(i);int slot=laptopStart?i:desktopSlot(id),ix=laptopStart?desktopMenuX()+15+(i%6)*60:left+5+(slot/5)*64,iy=laptopStart?desktopMenuY()+82+(i/6)*48:top+9+(slot%5)*68;
            if(x>=ix&&x<ix+60&&y>=iy&&y<iy+(laptopStart?46:61)){desktopDragged=id;desktopMoved=false;desktopDownX=desktopDragX=x;desktopDownY=desktopDragY=y;return true;}}
        return false;
    }
    private boolean desktopDrag(double x,double y){
        if(desktopDragged.isEmpty())return false;desktopDragX=x;desktopDragY=y;
        if(!desktopMoved&&Math.hypot(x-desktopDownX,y-desktopDownY)>5){desktopMoved=true;laptopStart=false;laptopPower=false;rebuildWidgets();}return true;
    }
    private boolean desktopDrop(double x,double y){
        if(desktopDragged.isEmpty())return false;String id=desktopDragged;desktopDragged="";
        if(!desktopMoved){desktopLaunch(id);return true;}
        if(x>=left+620&&x<left+pw&&y>=top+ph-55&&y<top+ph){theme.desktopSlots.remove(id);}
        else if(x>=left&&x<left+pw&&y>=top&&y<top+ph){
            int slot=Math.clamp((int)((x-left-5)/64),0,10)*5+Math.clamp((int)((y-top-9)/68),0,4);
            Integer old=theme.desktopSlots.get(id);String occupied=null;for(var entry:theme.desktopSlots.entrySet())if(!entry.getKey().equals(id)&&entry.getValue()==slot){occupied=entry.getKey();break;}
            if(occupied!=null){if(old==null){var used=new HashSet<>(theme.desktopSlots.values());int free=0;while(free<55&&used.contains(free))free++;if(free==55){rebuildWidgets();return true;}old=free;}theme.desktopSlots.put(occupied,old);}
            theme.desktopSlots.put(id,slot);
        }
        theme.save();rebuildWidgets();return true;
    }
    private static final String[] DESKTOP_PINNED={"browser","max","music","gallery","market","settings","contacts","youtube","doom","shop","solitaire","durak","game_mines","game_tetris","game_snake","game_2048","discs","phone"};
    private List<String> desktopApps(){var apps=new LinkedHashSet<String>(desktopIcons());apps.addAll(CORE_IDS);apps.addAll(DOWNLOADS);if(!theme.installed.contains("doom"))apps.remove("doom");return List.copyOf(apps);}
    private List<String> desktopEntries(){return !laptopSearch.isBlank()?desktopApps().stream().filter(id->appTitle(id).toLowerCase(Locale.ROOT).contains(laptopSearch.toLowerCase(Locale.ROOT))).toList():laptopAllApps?desktopApps():Arrays.stream(DESKTOP_PINNED).filter(id->!id.equals("doom")||theme.installed.contains("doom")).toList();}
    private String desktopTitle(){if(app.equals("discwrite"))return "Добавление трека";if(app.equals("groupinfo"))return "Участники";if(app.equals("settings"))return "Параметры";if(app.equals("home"))return "Рабочий стол";if(CORE_IDS.contains(app)||DOWNLOADS.contains(app))return appTitle(app);return "TurboMobile · "+app;}
    private void desktopLaunch(String id){laptopStart=false;laptopPower=false;laptopSearch="";laptopLastApp=id;launchApp(id);}
    private void desktopBounds(){int x=desktopLeft(),y=desktopTop();left=x;top=y;pw=760;ph=desktopHeight();}
    private void desktopBackdrop(GuiGraphicsExtractor g){int a=left,b=top,c=pw,d=ph;desktopBounds();desktopRender(g);left=a;top=b;pw=c;ph=d;}
    private int desktopTaskX(){return left+pw/2-135;}
    private int desktopMenuX(){return left+(pw-390)/2;}
    private int desktopMenuY(){return top+ph-372;}
    private void desktopStart(){laptopStart=!laptopStart;laptopPower=false;laptopSearch="";laptopAllApps=false;if(!app.equals("home")){laptopLastApp=app;contact="";goNow("home");}else rebuildWidgets();}
    private void desktopChromeWidgets(){
        int oldLeft=left,oldTop=top,oldPw=pw,oldPh=ph;desktopBounds();
        int tx=desktopTaskX();
        button("Пуск",tx,top+ph+1,28,27,this::desktopStart).hitOnly();
        button("Поиск",tx+30,top+ph+1,102,27,()->{if(!laptopStart)desktopStart();}).hitOnly();
        String[] pinned={"browser","gallery","music","max"};
        for(int i=0;i<pinned.length;i++){final String id=pinned[i];button(appTitle(id),tx+138+i*29,top+ph+1,27,27,()->desktopLaunch(id)).hitOnly();}
        left=oldLeft;top=oldTop;pw=oldPw;ph=oldPh;
        if(!app.equals("home")){
            button("Развернуть окно",left+pw-56,top+1,27,26,()->{laptopRestored=!laptopRestored;rebuildWidgets();}).hitOnly();
            button("Свернуть окно",left+pw-83,top+1,27,26,()->{laptopLastApp=app;contact="";goNow("home");}).hitOnly();
            button("Закрыть окно",left+pw-29,top+1,28,26,()->{contact="";goNow("home");}).hitOnly();
        }
    }
    private String closeComputerLabel(){return computer.monitor()?"Закрыть монитор":"Закрыть ноутбук";}
    private void desktopWidgets(){
        if(!laptopStart){
            for(int i=0;i<desktopIcons().size();i++){final String id=desktopIcons().get(i);button(appTitle(id),left+5+(desktopSlot(id)/5)*64,top+9+(desktopSlot(id)%5)*68,60,61,()->desktopLaunch(id)).hitOnly();}
            return;
        }
        int sx=desktopMenuX(),sy=desktopMenuY();
        var search=new PhoneEditBox(font,sx+40,sy+16,321,19,desktopColor(0xff1a1a1a,0xfff2f2f2),desktopColor(0xff656565,0xffb9b9b9));search.setHint(PhoneTheme.label("Введите запрос для поиска"));search.setValue(laptopSearch);search.setMaxLength(64);
        search.setResponder(value->{if(value.equals(laptopSearch))return;laptopSearch=value;minecraft.execute(()->{if(minecraft.gui.screen()==this&&laptopStart){rebuildWidgets();for(var child:children())if(child instanceof PhoneEditBox edit){setFocused(edit);edit.setFocused(true);edit.moveCursorToEnd(false);}}});});addRenderableWidget(search);
        button(laptopAllApps?"Назад":"Все приложения",sx+278,sy+51,84,18,()->{laptopAllApps=!laptopAllApps;rebuildWidgets();}).hitOnly();
        var apps=desktopEntries();int limit=Math.min(apps.size(),laptopAllApps||!laptopSearch.isBlank()?30:18);
        for(int i=0;i<limit;i++){final String id=apps.get(i);button(appTitle(id),sx+15+(i%6)*60,sy+82+(i/6)*48,60,46,()->desktopLaunch(id)).hitOnly();}
        if(!laptopAllApps&&laptopSearch.isBlank()){
            button("Последняя музыка",sx+23,sy+271,166,35,()->desktopLaunch("music")).hitOnly();
            button("Последние сообщения",sx+200,sy+271,166,35,()->desktopLaunch("max")).hitOnly();
        }
        button("Питание",sx+337,sy+334,30,29,()->{laptopPower=!laptopPower;rebuildWidgets();}).hitOnly();
        if(laptopPower)button(closeComputerLabel(),sx+232,sy+303,144,29,this::onClose).hitOnly();
    }
    private void desktopLogo(GuiGraphicsExtractor g,int x,int y,int size,int color){int gap=Math.max(1,size/10),side=(size-gap)/2;for(int r=0;r<2;r++)for(int c=0;c<2;c++)g.fill(x+c*(side+gap),y+r*(side+gap),x+c*(side+gap)+side,y+r*(side+gap)+side,color);}
    private void desktopText(GuiGraphicsExtractor g,String value,int x,int y,int width,int height,int color){PhoneTypography.centered(g,font,value,x+width/2,y,height,width,color);}
    private int desktopColor(int light,int dark){return theme.dark?dark:light;}
    private void desktopImage(GuiGraphicsExtractor g,String image,int x,int y,int size){
        if(theme.dark)image=switch(image){case "search","power","wifi","battery","minimize","maximize","restore","close"->image+"-dark";default->image;};
        var id=net.minecraft.resources.Identifier.fromNamespaceAndPath("vaporworks","textures/gui/desktop/"+image+".png");
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,id,x,y,0,0,size,size,1,1,1,1);
    }
    private void desktopIcon(GuiGraphicsExtractor g,String id,int x,int y,int size){
        String image=switch(id){case "browser"->"edge";case "market"->"store";case "gallery"->"photos";case "settings"->"settings";case "music"->"groove";case "discs"->"explorer";case "contacts"->"people";case "solitaire"->"soltaire";default->"";};
        if(!image.isEmpty())desktopImage(g,image,x,y,size);else PhoneButton.appTile(g,appIcon(id),appColor(id),x,y,size,false);
    }
    private boolean desktopHover(int x,int y,int w,int h){return desktopMouseX>=x&&desktopMouseX<x+w&&desktopMouseY>=y&&desktopMouseY<y+h;}
    private void desktopRender(GuiGraphicsExtractor g){
        PhoneWallpapers.drawDesktop(g,theme,left,top,pw,ph);
        for(int i=0;i<desktopIcons().size();i++){
            String id=desktopIcons().get(i);int slot=desktopSlot(id);if(desktopMoved&&id.equals(desktopDragged))continue;int x=left+5+(slot/5)*64,y=top+9+(slot%5)*68;
            if(!laptopStart&&desktopHover(x,y,60,61))PhoneButton.rounded(g,x,y,60,61,3,0x45ffffff);
            desktopIcon(g,id,x+16,y+3,28);desktopText(g,appTitle(id),x+1,y+39,58,8,computer.monitor()?0xfff4f4f4:desktopColor(0xff15253a,0xfff4f4f4));
        }
        if(desktopMoved&&!desktopDragged.isEmpty()){
            int removeY=top+ph-55;
            PhoneButton.rounded(g,left+620,removeY,135,42,6,desktopHover(left+620,removeY,135,42)?0xffb6404d:theme.surface());
            desktopText(g,"Удалить ярлык",left+625,removeY+15,125,10,theme.text());
            desktopIcon(g,desktopDragged,(int)desktopDragX-14,(int)desktopDragY-14,28);
        }
        if(!laptopStart)return;
        int sx=desktopMenuX(),sy=desktopMenuY();
        for(int i=5;i>0;i--)PhoneButton.rounded(g,sx-i,sy-i+3,390+i*2,368+i*2,7,0x09000000);
        PhoneButton.rounded(g,sx,sy,390,368,6,desktopColor(0xffeaf2fc,0xff242424));g.nextStratum();
        PhoneButton.rounded(g,sx+17,sy+11,356,27,4,desktopColor(0xffffffff,0xff343434));g.fill(sx+21,sy+36,sx+369,sy+38,0xff0067c0);
        desktopImage(g,"search",sx+24,sy+17,12);
        desktopText(g,laptopAllApps?"Все приложения":laptopSearch.isBlank()?"Закрепленные":"Результаты поиска",sx+28,sy+56,100,9,desktopColor(0xff202020,0xfff2f2f2));
        PhoneButton.rounded(g,sx+278,sy+51,84,18,3,desktopHover(sx+278,sy+51,84,18)?desktopColor(0xffffffff,0xff343434):desktopColor(0xfff6f9fe,0xff303030));
        desktopText(g,laptopAllApps?"‹ Назад":"Все приложения  ›",sx+282,sy+57,76,7,desktopColor(0xff222222,0xffeeeeee));
        var apps=desktopEntries();int limit=Math.min(apps.size(),laptopAllApps||!laptopSearch.isBlank()?30:18);
        for(int i=0;i<limit;i++){
            String id=apps.get(i);int x=sx+15+(i%6)*60,y=sy+82+(i/6)*48;
            if(desktopHover(x,y,60,46))PhoneButton.rounded(g,x,y,60,46,4,desktopColor(0x99ffffff,0x553f3f3f));
            desktopIcon(g,id,x+18,y,24);desktopText(g,appTitle(id),x+2,y+31,56,7,desktopColor(0xff1b1b1b,0xfff5f5f5));
        }
        if(apps.isEmpty())desktopText(g,"Ничего не найдено",sx+25,sy+120,340,9,desktopColor(0xff555555,0xffc0c0c0));
        if(!laptopAllApps&&laptopSearch.isBlank()){
            desktopText(g,"Рекомендуем",sx+28,sy+248,76,9,desktopColor(0xff202020,0xfff2f2f2));
            desktopImage(g,"groove",sx+28,sy+277,24);desktopText(g,"Музыка",sx+58,sy+276,100,8,desktopColor(0xff252525,0xfff4f4f4));desktopText(g,"Ваша библиотека",sx+58,sy+290,100,7,desktopColor(0xff666666,0xffb9b9b9));
            desktopIcon(g,"max",sx+205,sy+277,24);desktopText(g,"Макс",sx+235,sy+276,100,8,desktopColor(0xff252525,0xfff4f4f4));desktopText(g,"Сообщения",sx+235,sy+290,100,7,desktopColor(0xff666666,0xffb9b9b9));
        }
        g.fill(sx+1,sy+328,sx+389,sy+329,desktopColor(0xffd7e3f2,0xff383838));PhoneButton.rounded(g,sx+1,sy+329,388,38,5,desktopColor(0xffe2ecf9,0xff202020));
        PhoneButton.circle(g,sx+29,sy+338,21,desktopColor(0xffc0c9d7,0xff4b4b4b));PhoneIcons.draw(g,"contacts",sx+39,sy+348,14,desktopColor(0xff4b5665,0xffdedede));
        String owner=minecraft.player==null?"Пользователь":minecraft.player.getName().getString();desktopText(g,owner,sx+57,sy+346,140,8,desktopColor(0xff252525,0xfff4f4f4));
        if(desktopHover(sx+337,sy+334,30,29))PhoneButton.rounded(g,sx+337,sy+334,30,29,4,desktopColor(0x88ffffff,0x554f4f4f));
        desktopImage(g,"power",sx+345,sy+341,14);
        if(laptopPower){g.nextStratum();PhoneButton.rounded(g,sx+231,sy+301,146,31,4,desktopColor(0xfff9fbff,0xff353535));desktopText(g,closeComputerLabel(),sx+237,sy+312,134,8,desktopColor(0xff202020,0xfff2f2f2));}
    }
    private void desktopTaskbar(GuiGraphicsExtractor g){
        g.fill(left,top+ph,left+pw,top+ph+28,desktopColor(0xffe4edf8,0xff202020));g.fill(left,top+ph,left+pw,top+ph+1,desktopColor(0xfff9fbff,0xff353535));
        int tx=desktopTaskX();
        if(laptopStart||desktopHover(tx,top+ph+1,28,27))PhoneButton.rounded(g,tx,top+ph+2,28,24,3,desktopColor(0xfffafcff,0xff363636));
        desktopLogo(g,tx+6,top+ph+6,16,0xff087cf0);
        PhoneButton.rounded(g,tx+32,top+ph+5,98,20,10,desktopColor(0xfff4f7fc,0xff303030));desktopImage(g,"search",tx+37,top+ph+9,11);desktopText(g,"Поиск",tx+51,top+ph+11,37,7,desktopColor(0xff555555,0xffc0c0c0));
        String[] pinned={"browser","gallery","music","max"};
        for(int i=0;i<pinned.length;i++){int x=tx+138+i*29;if(desktopHover(x,top+ph+1,27,27)||app.equals(pinned[i]))PhoneButton.rounded(g,x,top+ph+2,27,24,3,desktopColor(0xfffafcff,0xff363636));desktopIcon(g,pinned[i],x+4,top+ph+4,20);if(app.equals(pinned[i]))PhoneButton.rounded(g,x+8,top+ph+25,11,2,1,0xff0078d4);}
        desktopText(g,"☁",left+9,top+ph+5,22,15,0xff3774a5);desktopText(g,"Ясно",left+32,top+ph+11,40,7,desktopColor(0xff333333,0xffeeeeee));
        desktopText(g,"РУС",left+pw-145,top+ph+11,24,7,desktopColor(0xff252525,0xfff4f4f4));desktopImage(g,"wifi",left+pw-114,top+ph+8,12);PhoneIcons.draw(g,"speaker",left+pw-91,top+ph+14,12,desktopColor(0xff333333,0xffeeeeee));
        desktopImage(g,"battery",left+pw-81,top+ph+7,14);
        desktopText(g,LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),left+pw-59,top+ph+5,52,7,desktopColor(0xff252525,0xfff4f4f4));
        desktopText(g,LocalDate.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy")),left+pw-59,top+ph+16,52,7,desktopColor(0xff252525,0xfff4f4f4));
    }
    private String shellDevice(){return switch(theme.device){
        case "handset_007","handset_006","handset_003","handset_008","handset_009","handset_010","handset_011","handset_012","handset_013" -> theme.device;
        case "handset_005","handset_004","handset_001" -> "handset_001";
        default -> "handset_002";
    };}
    private void drawDuoCamera(GuiGraphicsExtractor g,boolean outer){
        if(outer){
            int x=left+pw-19,y=top+31;
            PhoneButton.circle(g,x-5,y-5,10,0xff080c13);
            PhoneButton.circle(g,x-2,y-2,4,0xff253449);
            return;
        }
        int x=left+Math.round(pw*.70f),y=top+35;
        PhoneButton.circle(g,x-7,y-7,14,0x38202d40);
        for(int dx=-4;dx<=4;dx+=2){
            for(int dy=-4;dy<=4;dy+=2){
                if(dx*dx+dy*dy<=20)PhoneButton.rounded(g,x+dx,y+dy,1,1,0,0x6656657e);
            }
        }
    }
    private void signalIndicator(GuiGraphicsExtractor g,int color){if(laptop)return;
        g.nextStratum();
        // Use the same textured surface pipeline as the battery, after app content.
        // Raw GUI fills can sort behind the wallpaper in the extracted GUI renderer.
        for(int bar=0;bar<4;bar++){
            int height=4+bar*2;
            PhoneButton.rounded(g,left+pw-76+bar*5,top+22-height,3,height,1,
                bar<comms.signal()?color:((color&0xffffff)|0x77000000));
        }
    }
    private void shell(GuiGraphicsExtractor g){
        if(handDisplay)return;
        if(laptop&&!windowsDesktop()){
            g.nextStratum();g.fill(left-7,top-7,left+pw+7,top,0xff1f252f);g.fill(left-7,top,left,top+ph+7,0xff1f252f);g.fill(left+pw,top,left+pw+7,top+ph+7,0xff1f252f);g.fill(left,top+ph,left+pw,top+ph+7,0xff1f252f);g.fill(left,top,left+pw,top+25,theme.bg());g.fill(left,top+ph-20,left+pw,top+ph,theme.bg());
            
            desktopText(g,LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),left+pw-110,top+9,60,8,theme.text());
            desktopText(g,"×",left+pw-25,top+7,24,12,theme.text());PhoneButton.rounded(g,left+pw/2-25,top+ph-10,50,3,2,theme.text());return;
        }
        if(laptop){
            g.nextStratum();
            int ax=left,ay=top,aw=pw,ah=ph;desktopBounds();
            int bezel=hardware!=null||computer==KsepsMonitors.OLD_MONITOR?casing():0xff202833;
            g.fill(left-7,top-7,left+pw+7,top,bezel);
            g.fill(left-7,top,left,top+ph+35,bezel);g.fill(left+pw,top,left+pw+7,top+ph+35,bezel);
            g.fill(left-7,top+ph+28,left+pw+7,top+ph+35,bezel);
            desktopTaskbar(g);left=ax;top=ay;pw=aw;ph=ah;
            if(!app.equals("home")){
                PhoneButton.rounded(g,left,top,pw,28,6,desktopColor(0xfff3f3f3,0xff202020));g.fill(left,top+14,left+pw,top+28,desktopColor(0xfff3f3f3,0xff202020));
                desktopIcon(g,CORE_IDS.contains(app)||DOWNLOADS.contains(app)?app:"settings",left+8,top+9,11);
                PhoneTypography.left(g,font,desktopTitle(),left+26,top+11,7,pw-130,desktopColor(0xff252525,0xfff4f4f4));
                for(int i=0;i<3;i++){int bx=left+pw-83+i*27;boolean hover=desktopHover(bx,top+1,27,26);if(hover)PhoneButton.rounded(g,bx,top+1,27,26,3,i==2?0xffc42b1c:desktopColor(0xffe5e5e5,0xff3b3b3b));desktopImage(g,i==0?"minimize":i==1?(laptopRestored?"maximize":"restore"):(hover?"close-white":"close"),bx+9,top+10,9);}

            }
            return;
        }
        if(foldable!=null||mi9t()||melonPhone()||PhoneHandset.NOTHING.equals(theme.device))return;
        g.pose().pushMatrix();g.pose().translate(left+pw/2f,top+ph/2f);
        if(landscape)g.pose().rotate((float)Math.PI/2);
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,net.minecraft.resources.Identifier.fromNamespaceAndPath("vaporworks","textures/gui/phone/shell_"+shellDevice()+".png"),-124,-226,0,0,248,452,1488,2712,1488,2712);
        Integer paint=PhoneClient.modelColor();
        if(paint!=null&&PhoneStyle.shellCoversDisplay(theme.device))
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,net.minecraft.resources.Identifier.fromNamespaceAndPath("vaporworks","textures/gui/phone/trim_"+shellDevice()+".png"),-124,-226,0,0,248,452,1488,2712,1488,2712,0xff000000|paint);
        g.pose().popMatrix();
    }
    private net.minecraft.client.input.MouseButtonEvent pointer(net.minecraft.client.input.MouseButtonEvent e){return new net.minecraft.client.input.MouseButtonEvent(localX(e.x(),e.y()),localY(e.x(),e.y()),e.buttonInfo());}
    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e,boolean doubleClick){
        if (markup != null && e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            var canvas = markupCanvas();
            double x = localX(e.x(),e.y()), y = localY(e.x(),e.y());
            if (canvas.contains(x,y)) {
                markup.stroke(canvas,x,y);
                return true;
            }
        }
        if(!handDisplay&&foldable!=null&&closingAt==0&&opening()>=.99f&&!hingeMoving()
                &&!doomFullscreen&&!doomMouseCaptured()&&hingeButtonHit(e.x(),e.y())){
            if(e.button()==InputConstants.MOUSE_BUTTON_LEFT){hingeButtonPressed=true;toggleHandsetHinge();}
            return true;
        }
        if(flipCover()||hingeMoving()||theme.bricked)return true;
        if(doomMouseCaptured()){if(e.button()==InputConstants.MOUSE_BUTTON_LEFT)doom.key(29,true);return true;}
        if(doomFullscreen&&app.equals("doom"))return super.mouseClicked(e,doubleClick);
        if(closingAt>0||opening()<.99f)return true;
        if(!comms.phase().equals("idle"))return e.button() == InputConstants.MOUSE_BUTTON_LEFT
                && super.mouseClicked(pointer(e),doubleClick);
        if(appZoomBlocksPointer())return true;
        if(foldButtonHit(e.x(),e.y())){if(e.button()==InputConstants.MOUSE_BUTTON_LEFT)toggleLaptopFold();return true;}
        double xx=localX(e.x(),e.y()),yy=localY(e.x(),e.y());
        if(noticeVisible()){
            int x=noticeX(),y=noticeY(),w=pw-36;
            if(e.button()==InputConstants.MOUSE_BUTTON_LEFT&&xx>=x&&xx<x+w&&yy>=y+76&&yy<y+108)
                noticeAction(xx>=x+w/2);
            return true;
        }
        if(hardware!=null&&hardware.click(xx,yy,e.button()))return true;
        if(lockVisible()){
            if(super.mouseClicked(pointer(e),doubleClick))return true;
            if(lockMode.equals("lock")&&e.button()==InputConstants.MOUSE_BUTTON_LEFT&&
                    xx>=left&&xx<left+pw&&yy>=top+30&&yy<top+ph){
                lockGesture=true;lockDownX=xx;lockDownY=yy;return true;
            }
            return false;
        }
        if(laptop&&!windowsDesktop()&&(yy<top+25||yy>top+ph-22))return super.mouseClicked(pointer(e),doubleClick);
        if(windowsDesktop()&&!app.equals("home")&&yy>=top&&yy<top+28&&xx>=left&&xx<left+pw){
            if(xx<left+pw-83&&e.button()==com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT){if(doubleClick){laptopRestored=!laptopRestored;rebuildWidgets();return true;}if(!laptopRestored){laptopRestored=true;rebuildWidgets();}windowDragging=true;windowDragX=xx;windowDragY=yy;return true;}
            return super.mouseClicked(pointer(e),doubleClick);
        }
        if(windowsDesktop()&&yy>=top+ph+(440-ph)/2)return super.mouseClicked(pointer(e),doubleClick);
        if(laptop&&!windowsDesktop()&&app.equals("home"))return super.mouseClicked(pointer(e),doubleClick);
        if(windowsDesktop()&&app.equals("home")){
            if(desktopPress(xx,yy,e.button()))return true;
            if(laptopStart&&(xx<desktopMenuX()||xx>desktopMenuX()+390||yy<desktopMenuY()||yy>desktopMenuY()+368)){laptopStart=false;laptopPower=false;rebuildWidgets();return true;}
            return super.mouseClicked(pointer(e),doubleClick);
        }
        if(homeMenu){
            if(e.button()==InputConstants.MOUSE_BUTTON_LEFT&&xx>=homeMenuX+4&&xx<homeMenuX+160&&yy>=homeMenuY+4&&yy<homeMenuY+72)
                homeMenuAction(yy>=homeMenuY+38);
            else closeHomeMenu();
            return true;
        }
        if(app.equals("home")&&!lockVisible()&&comms.phase().equals("idle")&&e.button()==InputConstants.MOUSE_BUTTON_RIGHT&&xx>=left+8&&xx<left+pw-8&&yy>=top+38&&yy<top+PhoneStyle.dockY(theme.device,ph)){
            int slot=homeCell(xx,yy);boolean occupied=false;
            for(String id:homeApps())if(theme.appSlots.getOrDefault(id,-2)==slot)occupied=true;
            if(!occupied&&widgetAt(xx,yy).isEmpty()) openHomeMenu(xx,yy);
            return true;
        }
        int statusTop=top+(controlHint?74:35);
        if(System.currentTimeMillis()<statusUntil&&xx>=left+16&&xx<=left+pw-16&&yy>=statusTop&&yy<=statusTop+18+Math.min(controlHint?9:4,font.split(PhoneTheme.label(status),pw-(controlHint?72:56)).size())*12){
            if(controlHint){statusUntil=0;controlHint=false;statusGesture=false;statusDx=statusDy=0;return true;}
            statusGesture=true;statusDownX=xx;statusDownY=yy;return true;
        }
        if(worldPhoto()!=null&&e.button()==InputConstants.MOUSE_BUTTON_LEFT){
            boolean round=app.equals("round");
            int w=round?160:photoWidth(),x=left+(pw-w)/2,y=round?top+102:photoTop();
            if((!round||roundDraft==null)&&xx>=x&&xx<x+w&&yy>=y&&yy<y+(round?w:photoHeight())){
                photoDragging=true;return true;
            }
        }
        if((app.equals("accent")||app.equals("strapcolor")||app.equals("style"))&&pickColor(xx,yy)){colorDragging=true;return true;}
        if(webOpen()){
            if(webMenu){
                if(xx>=left+pw-166&&xx<=left+pw-16&&yy>=top+66&&yy<top+182)return super.mouseClicked(pointer(e),doubleClick);
                toggleWebMenu();
                return true;
            }
            webFocus=webInside(xx,yy);webTextFocus(false);if(webFocus){setFocused(null);if(browserAddress!=null)browserAddress.setFocused(false);syncWebTextFocus();if(e.button()==InputConstants.MOUSE_BUTTON_RIGHT&&app.equals("browser")){toggleWebMenu();return true;}webPressed=true;webPressedButton=webButton(e.button());browser.mouse(501,webX(xx),webY(yy),webPressedButton);return true;}}
        if(app.equals("solitaire")&&!lockVisible()&&comms.phase().equals("idle")&&e.button()==InputConstants.MOUSE_BUTTON_LEFT&&solitaireDown(xx,yy))return true;
        if(theme.bricked)return true;
        if(e.button()==InputConstants.MOUSE_BUTTON_LEFT&&app.equals("home")&&PhoneStyle.pixel(theme.device)&&comms.phase().equals("idle")&&xx>=left+13&&xx<left+pw-13&&yy>=top+ph-42&&yy<top+ph-17){launchApp("browser");if(browser!=null){browser.home();rebuildWidgets();}webFocus=false;webTextFocus(false);if(browserAddress!=null){setFocused(browserAddress);browserAddress.setFocused(true);browserAddress.setHighlightPos(0);}return true;}
        if(!theme.bricked&&app.equals("home")&&comms.phase().equals("idle")&&e.button()==com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT&&xx>=left&&xx<left+pw&&yy>=top+38&&yy<top+ph-17){
            homeGesture=true;homeDownX=homePointerX=xx;homeDownY=homePointerY=yy;homeDownAt=homeEdgeAt=System.currentTimeMillis();pressedHome="";
            pressedHomeSlot = homeCell(xx,yy);
            if (PhoneLauncherGrid.recent(pressedHomeSlot)) {
                int index = PhoneLauncherGrid.recentIndex(pressedHomeSlot);
                if (index < recentDock.size()) pressedHome = recentDock.get(index);
            } else {
                for (var entry : theme.appSlots.entrySet()) if (entry.getValue() == pressedHomeSlot) pressedHome = entry.getKey();
                String widget = widgetAt(xx, yy);
                if (!widget.isEmpty()) pressedHome = widget;
            }
            return true;
        }
        if(gameOpen()&&comms.phase().equals("idle")&&!game.over&&!game.paused){
            int gameLeft=left+(pw-236)/2;
            boolean primary = e.button() == InputConstants.MOUSE_BUTTON_LEFT;
            boolean rotate = game.orbBurst != null && e.button() == InputConstants.MOUSE_BUTTON_RIGHT;
            if ((primary || rotate) && arcadeInput.press(game, PhoneArcadeInput.bounds(left, top, pw, ph),
                    e.button(), xx, yy, orbOrbit || rotate)) return true;
            if(game.kind==PhoneGame.Kind.DINO&&e.button()==InputConstants.MOUSE_BUTTON_LEFT&&xx>=gameLeft+16&&xx<=gameLeft+220&&yy>=top+110&&yy<top+370){game.key(32);return true;}
            if(game.kind==PhoneGame.Kind.BLOCK&&!game.over&&!game.paused){for(int i=0;i<3;i++)if(xx>=gameLeft+17+i*68&&xx<gameLeft+75+i*68&&yy>=top+337&&yy<top+382&&game.tray[i]!=null){game.selected=i;blockDragging=true;blockX=xx;blockY=yy;return true;}}
            int c=PhoneGamesView.cell(game),bx=PhoneGamesView.bx(game,gameLeft),by=PhoneGamesView.by(top);
            if(xx>=bx&&xx<bx+c*game.width&&yy>=by&&yy<by+c*game.height){if(game.kind==PhoneGame.Kind.MERGE){mergeSwipe=true;mergeDownX=xx;mergeDownY=yy;return true;}game.click((int)(xx-bx)/c,(int)(yy-by)/c,e.button()==com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);return true;}
        }
        if(comms.phase().equals("idle")&&(conversation()||contactListOpen())&&yy>=viewportTop()&&yy<viewportBottom()){
            if(xx>=left+pw-12&&xx<left+pw&&scrollLimit>0){draggingScroll=true;dragScroll(yy);return true;}
            for(var hit:List.copyOf(contentHits))if(hit.contains(xx,yy)){hit.action().run();return true;}
        }
        if(scrollPanel!=null&&scrollPanel.mouseClicked(pointer(e),doubleClick)){setFocused(scrollPanel);return true;}
        return super.mouseClicked(pointer(e),doubleClick);
    }
    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent e){
        if (!comms.phase().equals("idle")) arcadeInput.cancel();
        if (arcadeInput.release(e.button(),localX(e.x(),e.y()),localY(e.x(),e.y()))) return true;
        if (markup != null && markup.drawing()) { markup.stopStroke(); return true; }
        if(photoDragging){photoDragging=false;return true;}if(hingeButtonPressed){hingeButtonPressed=false;return true;}if(flipCover()||hingeMoving())return true;if(desktopDrop(localX(e.x(),e.y()),localY(e.x(),e.y())))return true;if(windowDragging){windowDragging=false;return true;}if(hardware!=null&&hardware.release())return true;if(theme.bricked)return true;if(gameOpen()&&game.kind==PhoneGame.Kind.DINO&&e.button()==InputConstants.MOUSE_BUTTON_LEFT)game.dino.releaseJump();if(solitaireDragging){solitaireDrop(localX(e.x(),e.y()),localY(e.x(),e.y()));return true;}if(statusGesture){statusGesture=false;if(Math.abs(statusDx)>24||statusDy< -12)statusUntil=0;statusDx=statusDy=0;return true;}if(colorDragging){colorDragging=false;return true;}if(mergeSwipe){mergeSwipe=false;double dx=localX(e.x(),e.y())-mergeDownX,dy=localY(e.x(),e.y())-mergeDownY;if(gameOpen()&&Math.hypot(dx,dy)>12)game.key(Math.abs(dx)>Math.abs(dy)?dx>0?262:263:dy>0?264:265);return true;}if(webOpen()&&webPressed){webPressed=false;browser.mouse(502,webX(localX(e.x(),e.y())),webY(localY(e.x(),e.y())),webButton(e.button()));return true;}if(doomMouseCaptured()){if(e.button()==InputConstants.MOUSE_BUTTON_LEFT)doom.key(29,false);return true;}if(blockDragging){blockDragging=false;var shape=game.tray[game.selected];if(shape!=null){int c=PhoneGamesView.cell(game);int x=(int)Math.floor((localX(e.x(),e.y())-PhoneGamesView.bx(game,left+(pw-236)/2))/c-shape[0].length/2.0+.5);int y=(int)Math.floor((localY(e.x(),e.y())-PhoneGamesView.by(top))/c-shape.length/2.0+.5);game.click(x,y,false);}return true;}if(lockGesture&&e.button()==InputConstants.MOUSE_BUTTON_LEFT){
        lockGesture=false;
        double dy=lockDownY-localY(e.x(),e.y()),dx=localX(e.x(),e.y())-lockDownX;
        if(lockVisible()&&lockMode.equals("lock")&&dy>30&&dy>Math.abs(dx))unlockGesture();
        return true;
    }if(homeGesture){finishHomeGesture(localX(e.x(),e.y()),localY(e.x(),e.y()));return true;
        }if(draggingScroll){draggingScroll=false;return true;}if(scrollPanel!=null&&scrollPanel.mouseReleased(pointer(e)))return true;return super.mouseReleased(pointer(e));}
    private boolean removableHome(){return draggedHome.startsWith("@")||DOWNLOADS.contains(draggedHome);}
    private boolean homeRemoveTarget(double x,double y){return removableHome()&&x>=left+44&&x<left+pw-44&&y>=top+35&&y<top+69;}
    private void startHomeDrag(long now) {
        if (draggedHome.isEmpty() && !pressedHome.isEmpty() && !PhoneLauncherGrid.recent(pressedHomeSlot)
                && now - homeDownAt >= 280 && Math.hypot(homePointerX - homeDownX, homePointerY - homeDownY) < 10) {
            draggedHome = pressedHome;
            rebuildWidgets();
        }
    }
    private void finishHomeGesture(double x,double y){
        homePointerX=x;homePointerY=y;
        float releasedShift=pageShift();String pressed=pressedHome;
        int pressedSlot = pressedHomeSlot;
        homeGesture=false;pressedHome="";pressedHomeSlot=-1;
        pageFrom=releasedShift;pageAt=System.currentTimeMillis();previousHome=-1;
        if(!draggedHome.isEmpty()){
            var widget=homeWidget(draggedHome);
            if(homeRemoveTarget(x,y)){
                if(widget!=null)theme.homeWidgets.remove(widget);
                else {theme.installed.remove(installKey(draggedHome));theme.appSlots.remove(draggedHome);theme.recentApps.remove(draggedHome);}
                theme.save();
            }
            else if (widget != null) {
                var target = widgetDrop(launcherGrid(), x, y);
                if (widgetFits(widget, target, theme.homeWidgets)) {
                    target.place(widget);
                    homeGroup = target.group();
                    avoidWidgetIcons();
                    theme.save();
                }
            } else {
                int slot = homeCell(x, y);
                if (slot >= 0) {
                    if (!PhoneHomeLayout.dock(slot)) makeRoomForApp(slot);
                    if (!widgetBlocksSlot(slot)) {
                        PhoneHomeLayout.move(theme.appSlots, draggedHome, slot);
                        if (!PhoneHomeLayout.dock(slot)) homeGroup = PhoneLauncherGrid.group(slot);
                        avoidWidgetIcons();
                        theme.save();
                    }
                }
            }
            theme.homePages=launcherPages();homeGroup=Math.min(homeGroup,launcherLastGroup());
            draggedHome="";pageFrom=0;rebuildWidgets();
        }else if(Math.abs(x-homeDownX)>40&&Math.abs(x-homeDownX)>Math.abs(y-homeDownY))turnHome(x<homeDownX?1:-1);
        else if (Math.hypot(x - homeDownX, y - homeDownY) < 10 && !pressed.isEmpty()) {
            pageFrom = 0;
            var widget = homeWidget(pressed);
            if (widget != null) {
                homeGroup = WidgetPosition.of(widget).group();
                go("widgets");
            } else if (PhoneLauncherGrid.recent(pressedSlot)) {
                launchHomeIcon(pressed, pressedSlot);
            } else if (theme.appSlots.containsKey(pressed)) {
                launchHomeIcon(pressed, theme.appSlots.get(pressed));
            }
        }
    }
    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent e,double dx,double dy){
        if (!comms.phase().equals("idle")) arcadeInput.cancel();
        if (arcadeInput.drag(e.button(),localX(e.x(),e.y()),localY(e.x(),e.y()))) return true;
        if (markup != null && markup.drawing()) {
            markup.stroke(markupCanvas(),localX(e.x(),e.y()),localY(e.x(),e.y()));
            return true;
        }
        if(photoDragging&&worldPhoto()!=null){worldPhoto.aim(dx/phoneScale(),dy/phoneScale());return true;}if(flipCover()||hingeMoving())return true;if(desktopDrag(localX(e.x(),e.y()),localY(e.x(),e.y())))return true;if(windowDragging){double xx=localX(e.x(),e.y()),yy=localY(e.x(),e.y());windowX=Math.clamp(windowX+(int)Math.round(xx-windowDragX),-60,60);windowY=Math.clamp(windowY+(int)Math.round(yy-windowDragY),-40,40);windowDragX=xx;windowDragY=yy;rebuildWidgets();return true;}if(hardware!=null&&hardware.drag(localX(e.x(),e.y()),localY(e.x(),e.y())))return true;if(theme.bricked)return true;if(solitaireDragging){solitaireX=localX(e.x(),e.y());solitaireY=localY(e.x(),e.y());return true;}if(statusGesture){statusDx=localX(e.x(),e.y())-statusDownX;statusDy=localY(e.x(),e.y())-statusDownY;return true;}if(colorDragging){pickColor(localX(e.x(),e.y()),localY(e.x(),e.y()));return true;}if(mergeSwipe)return true;if(webOpen()&&webPressed){browser.mouse(506,webX(localX(e.x(),e.y())),webY(localY(e.x(),e.y())),webButton(e.button()));return true;}if(doomMouseCaptured())return true;if(blockDragging){blockX=localX(e.x(),e.y());blockY=localY(e.x(),e.y());return true;}if(lockGesture)return true;if(homeGesture){
            startHomeDrag(System.currentTimeMillis());
            homePointerX=localX(e.x(),e.y());homePointerY=localY(e.x(),e.y());return true;}
        if(draggingScroll){dragScroll(localY(e.x(),e.y()));return true;}if(scrollPanel!=null&&scrollPanel.mouseDragged(pointer(e),(dx*Math.cos(contentAngle())+dy*Math.sin(contentAngle()))/phoneScale(),(-dx*Math.sin(contentAngle())+dy*Math.cos(contentAngle()))/phoneScale()))return true;return super.mouseDragged(pointer(e),(dx*Math.cos(contentAngle())+dy*Math.sin(contentAngle()))/phoneScale(),(-dx*Math.sin(contentAngle())+dy*Math.cos(contentAngle()))/phoneScale());}
    private void dragScroll(double yy){
        int h=viewportBottom()-viewportTop();int thumb=Math.max(22,(int)(h*(double)h/(h+scrollLimit)));
        double fraction=Math.clamp((yy-viewportTop()-thumb/2.0)/Math.max(1,h-thumb),0,1);
        if(conversation())chatScroll=chatTarget=(1-fraction)*scrollLimit;else contactScroll=contactTarget=fraction*scrollLimit;
    }
    @Override public void mouseMoved(double x,double y){if(flipCover()||hingeMoving())return;if(webOpen()&&webInside(localX(x,y),localY(x,y)))browser.mouse(503,webX(localX(x,y)),webY(localY(x,y)),0);if(doomMouseCaptured())return;super.mouseMoved(localX(x,y),localY(x,y));}
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){
        if(flipCover()||hingeMoving()||theme.bricked||lockVisible()||closingAt>0)return true;
        if(comms.phase().equals("idle")&&appZoomBlocksPointer())return true;
        if(hardware!=null&&hardware.scroll(localX(x,y),localY(x,y),horizontal,vertical))return true;
        if(webOpen()&&webInside(localX(x,y),localY(x,y))){webWheel-=vertical*80;int amount=(int)webWheel;webWheel-=amount;if(amount!=0)browser.scroll(webX(localX(x,y)),webY(localY(x,y)),amount);return true;}
        if(!theme.bricked&&app.equals("home")&&comms.phase().equals("idle")&&Math.abs(horizontal)+Math.abs(vertical)>.1){
            if(System.currentTimeMillis()-homeWheelAt>220){homeWheelAt=System.currentTimeMillis();turnHome(Math.abs(horizontal)>.1?(horizontal<0?1:-1):(vertical<0?1:-1));}return true;
        }
        if(comms.phase().equals("idle")&&(conversation()||contactListOpen())&&localX(x,y)>=left&&localX(x,y)<left+pw&&localY(x,y)>=viewportTop()&&localY(x,y)<viewportBottom()){
            if(conversation())chatTarget=Math.clamp(chatTarget+vertical*32,0,scrollLimit);
            else contactTarget=Math.clamp(contactTarget-vertical*32,0,scrollLimit);
            return true;
        }
        return super.mouseScrolled(localX(x,y),localY(x,y),horizontal,vertical);
    }
    @Override public void removed(){arcadeInput.cancel();captureRequested=false;closeMarkup();closeWorldPhoto();closeRound();videoView.close();cancelVoice();webTextFocus(false);if(railwayApp!=null)railwayApp.close();if(browser!=null){browser.detach();browser=null;}if(doomMouse)doomCapture(false);if(doom!=null){doom.close();doom=null;}PhoneTypography.clear();PhonePictureView.clear();PhoneClient.capture=false;if(minecraft.getConnection()!=null)request("close","","",0);super.removed();}
    @Override public boolean isPauseScreen(){return false;}
}
