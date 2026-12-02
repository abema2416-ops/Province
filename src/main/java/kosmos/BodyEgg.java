package kosmos;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;

/** An egg of a space body: put it on the ground — the body appears high above (70 blocks, like in the Bedrock mod). */
public class BodyEgg extends Item {
	public final Kind kind;
	public BodyEgg(Kind kind, Settings s) { super(s); this.kind = kind; }

	@Override public ActionResult useOnBlock(ItemUsageContext ctx) {
		if (ctx.getWorld().isClient) return ActionResult.SUCCESS;
		BlockPos p = ctx.getBlockPos();
		double lift = Math.max(70, kind.r0 + (kind.heat > 0 ? Physics.HEAT_ZONE : 10) + 10);
		Kosmos.spawn((ServerWorld) ctx.getWorld(), kind, p.getX() + 0.5, p.getY() + lift, p.getZ() + 0.5);
		PlayerEntity pl = ctx.getPlayer();
		if (pl != null) {
			pl.sendMessage(Text.literal(kind.nameRu + " появилась в " + (int) lift + " блоках над вами."), true);
			if (!pl.isCreative()) ctx.getStack().decrement(1);
		}
		return ActionResult.CONSUME;
	}
}
