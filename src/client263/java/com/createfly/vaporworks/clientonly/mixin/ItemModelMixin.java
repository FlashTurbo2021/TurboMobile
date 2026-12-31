package com.createfly.vaporworks.clientonly.mixin;
import com.createfly.vaporworks.clientonly.ClientMod;
import com.createfly.vaporworks.clientonly.FramedDeviceModels;
import com.createfly.vaporworks.client.PhoneHandMode;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(ItemModelResolver.class)
public class ItemModelMixin {
    // Prepare the visual copy before model-selection wrappers such as RPF run.
    @ModifyVariable(method={"updateForTopItem","appendItemLayers"},at=@At("HEAD"),argsOnly=true)
    private ItemStack vaporworks$model(ItemStack original,net.minecraft.client.renderer.item.ItemStackRenderState state,ItemStack stack,net.minecraft.world.item.ItemDisplayContext context,net.minecraft.world.level.Level level,net.minecraft.world.entity.ItemOwner owner,int seed){
        Identifier deviceModel = FramedDeviceModels.bundledModel(original);
        if (deviceModel != null) {
            ItemStack visual = original.copy();
            visual.set(DataComponents.ITEM_MODEL, deviceModel);
            return visual;
        }
        String laptop=com.createfly.vaporworks.clientonly.LaptopDevices.model(original);
        if(laptop!=null&&com.createfly.vaporworks.clientonly.LaptopDevices.available(laptop)){
            ItemStack visual=original.copy();visual.set(DataComponents.ITEM_MODEL,Identifier.fromNamespaceAndPath("vaporworks","portable_"+laptop));return visual;
        }
        var d=ClientMod.device(original);if(d==null)return original;
        ItemStack visual=original.copy();
        // Power is derived from the real rename; only the rendering copy changes.
        if(d.model().kind().equals("emitter")){
            var old=visual.getOrDefault(DataComponents.CUSTOM_MODEL_DATA,net.minecraft.world.item.component.CustomModelData.EMPTY);
            var floats=new java.util.ArrayList<>(old.floats());if(floats.isEmpty())floats.add((float)d.watts());else floats.set(0,(float)d.watts());
            visual.set(DataComponents.CUSTOM_MODEL_DATA,new net.minecraft.world.item.component.CustomModelData(floats,old.flags(),old.strings(),old.colors()));
        }
        var mc=net.minecraft.client.Minecraft.getInstance();
        if(d.model().kind().equals("phone")&&(owner==mc.player||(owner==null&&context==net.minecraft.world.item.ItemDisplayContext.GUI))){
            Integer color=com.createfly.vaporworks.client.PhoneClient.modelColor(d.model().id());
            if(color!=null){
                var old=visual.getOrDefault(DataComponents.CUSTOM_MODEL_DATA,net.minecraft.world.item.component.CustomModelData.EMPTY);
                var colors=new java.util.ArrayList<>(old.colors());if(colors.isEmpty())colors.add(color);else colors.set(0,color);
                visual.set(DataComponents.CUSTOM_MODEL_DATA,new net.minecraft.world.item.component.CustomModelData(old.floats(),old.flags(),old.strings(),colors));
            }
        }
        String id = d.model().id();
        if (owner == mc.player && mc.player != null && (context == net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || context == net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)
                && PhoneHandMode.foldable(id)) {
            id += PhoneHandMode.unfolded(id) ? "_open" : "";
        }
        visual.set(DataComponents.ITEM_MODEL,Identifier.fromNamespaceAndPath("vaporworks",id));return visual;
    }
}
