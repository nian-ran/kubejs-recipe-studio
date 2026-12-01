package cn.howxu.kubejshandcopy;

import java.util.*;
import java.lang.reflect.*;

/** Tests the actual draw/hit geometry across every editor type and supported widths. */
public final class EditorSlotLayoutRegression {
    record Rect(int x,int y,int w,int h,String label) {
        boolean intersects(Rect b) {return x<b.x+b.w && x+w>b.x && y<b.y+b.h && y+h>b.y;}
    }
    static int checks;
    static void check(boolean p,String why){checks++;if(!p)throw new AssertionError(why);}
    static Object call(String name,Object...args)throws Exception {
        Class<?>[] signature=Arrays.stream(args).map(v->v instanceof Integer?int.class:v instanceof Boolean?boolean.class:v.getClass()).toArray(Class<?>[]::new);
        Method m=RecipeCreatorOverlay.class.getDeclaredMethod(name,signature);m.setAccessible(true);return m.invoke(null,args);
    }
    static void set(String name,Object value)throws Exception {Field f=RecipeCreatorOverlay.class.getDeclaredField(name);f.setAccessible(true);f.set(null,value);}
    public static void main(String[] args)throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(List.of(),List.of(),List.of(),List.of(),Map.of());
        net.neoforged.fml.ModList.of(List.of(),List.of());
        net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();
        set("left",0);set("top",0);set("stageWidth",240);set("panelHeight",500);
        int types=0;
        for(int width:new int[]{410,450,520,640,800})for(var type:RecipeSnippetGenerator.Type.values()) {
            if(type==RecipeSnippetGenerator.Type.EXISTING||type==RecipeSnippetGenerator.Type.REMOVE)continue;
            types++;set("type",type);set("panelWidth",width+240);
            if(RecipeSnippetGenerator.isPneumaticCraft(type))call("resetPneumaticFields");
            List<Rect> slots=new ArrayList<>();
            for(boolean output:new boolean[]{false,true}) {
                int count=(int)call(output?"outputSlotCount":"inputSlotCount");
                int size=(int)call(output?"outputSlotSize":"inputSlotSize");
                for(int i=0;i<count;i++) {
                    if(!(boolean)call("isSupportedMiSlot",output,i))continue;
                    Rect r=new Rect((int)call(output?"outputSlotX":"inputSlotX",i),(int)call(output?"outputSlotY":"inputSlotY",i),size,size,(output?"out":"in")+i);
                    check(r.x>=0&&r.x+r.w<=width,"outside form "+type+" width "+width+" "+r);
                    for(Rect previous:slots)check(!r.intersects(previous),"overlap "+type+" width "+width+" "+r+" / "+previous);
                    slots.add(r);
                }
            }
            if((boolean)call("hasOldRecipeControls")) {
                Rect controls=new Rect((int)call("oldRecipeControlsX"),(int)call("oldRecipeControlsY"),(int)call("oldRecipeControlsWidth"),20,"old recipe controls");
                for(Rect r:slots)check(!r.intersects(controls),"controls cover slot "+type+" width "+width+" "+r);
                if(type==RecipeSnippetGenerator.Type.EIDOLON_CRUCIBLE)for(int i=0;i<4;i++)check(!controls.intersects(new Rect(211,101+i*42,42,21,"stirs")),"controls cover crucible stir field");
                if(type==RecipeSnippetGenerator.Type.EIDOLON_WORKTABLE)check(!controls.intersects(new Rect(136,88,124,9,"reagents heading")),"controls cover worktable heading");
            }
            if(RecipeSnippetGenerator.isModernIndustrialization(type)) {
                MachineSlotLayout layout=MachineSlotLayout.forWidth(width);
                check(layout.size()>=28,"MI slots still small");
                for(Rect r:slots)check(r.y+r.h<=layout.fieldsY()-12,"MI slot covers parameters "+type);
                check(layout.fieldsY()+101<layout.hintY(),"MI field/hint overlap");
                check(layout.minimumHeight()-54>layout.hintY()+10,"MI hint/footer overlap");
            }
            if(type.name().startsWith("MEK_"))for(Rect r:slots)check(r.y+r.h<=184,"Mek parameter overlap "+type);
            if(type.name().startsWith("LYCHEE_")||RecipeSnippetGenerator.isImmersiveEngineering(type))for(Rect r:slots)check(r.y+r.h<=206,"machine parameter overlap "+type);
            if(type==RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY)for(Rect r:slots)check(r.y+r.h<=176,"sequence toolbar overlap");
            if(AdditionalRecipeCompatibility.supports(type)) {
                int fieldTop=AdditionalRecipeCompatibility.fieldTop(type);
                if(!AdditionalRecipeCompatibility.parameters(type).isEmpty()||!AdditionalRecipeCompatibility.chemicals(type).isEmpty())
                    for(Rect r:slots)check(r.y+r.h<=fieldTop-6,"additional parameter overlaps slot "+type);
                check(AdditionalRecipeCompatibility.minimumHeight(type)-54>AdditionalRecipeCompatibility.hintTop(type)+37,"additional hint overlaps footer "+type);
            }
            if(type==RecipeSnippetGenerator.Type.CREATE_COMPACTING || type==RecipeSnippetGenerator.Type.CREATE_MIXING
                    || type==RecipeSnippetGenerator.Type.DIESEL_BASIN_FERMENTING) {
                Rect frame=new Rect(18,(int)call("gridFrameY"),(int)call("gridExtent")+12,(int)call("gridExtent")+12,"grid frame");
                for(Rect r:slots)if(r.label.equals("in9")||r.label.equals("in10"))check(!r.intersects(frame),"fluid slot touches grid frame");
            }
            if(type==RecipeSnippetGenerator.Type.BLASTING) {
                check((int)call("inputSlotSize")>=40&&(int)call("outputSlotSize")>=40,"single slots still small");
                check((int)call("inputSlotY",0)==(int)call("outputSlotY",0),"single IO not aligned");
            }
        }
        System.out.println("EDITOR_SLOT_LAYOUT_PASS "+types+" type/width combinations; "+checks+" checks");
    }
}
