package net.safirey.hollowhours;

import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** Offline check against the packaged poses and the server API's real box math. */
public final class FlightCheck {
    private static void require(boolean success,String label) {
        if(!success) throw new AssertionError(label);
    }

    private static Vector socket(int style) {
        double[] pose=new double[308], point=new double[4];
        int[] species={0,35,36,38,36,37,40};
        if(style<=3) {
            require(Blood.combat_pose(species[style],style==2?1:2,2,0,0,0,0,0,pose)==28,"combat rig");
        } else {
            double[] state=new double[32],cue=new double[12],out=new double[7];
            state[1]=1;
            state[2]=-1;
            for(int t=0;t<120;t++) {
                require(Blood.figure_tick(species[style],t,0,0,8,0,0,1,false,state,cue,pose)==28,"figure rig");
                if(Blood.combat_scare(species[style],t,120,out)) break;
            }
            require(out[6]==style,"script cast");
        }
        require(Blood.combat_socket(style,true,pose,point),"missing socket "+style);
        int[] sockets={0,21,22,22,10,26,19};
        require(point[3]==sockets[style],"wrong attachment "+style);
        return new Vector(point[0],point[1],point[2]);
    }

    public static void main(String[] args) {
        for(int style=1;style<=6;style++) {
            Vector start=socket(style);
            for(int scenario=0;scenario<3;scenario++) {
                BoundingBox player=new BoundingBox(-.3,0,7.7,.3,1.8,8.3);
                Vector aim=player.getCenter().subtract(start);
                double z=(start.getZ()+8)*.5;
                BoundingBox door=new BoundingBox(-1,0,z,1,4,z+.0625);
                double[] path=new double[11], hit=new double[6];
                require(Blood.combat_throw(style,aim.getX(),aim.getY(),aim.getZ(),path),"aim");
                Vector heading=new Vector(path[0],path[1],path[2]);
                int contacts=0,stops=0,tick=0;
                for(;tick<36;tick++) {
                    if(scenario==1 && tick==2) player.shift(1.3,0,0);
                    Vector from=start.clone().add(heading.clone().multiply(path[6]));
                    Vector step=heading.clone().multiply(path[7]-path[6]);
                    double wall=scenario==2 ? FlightTrace.entry(door,from,step,step.length()) : Double.POSITIVE_INFINITY;
                    double target=FlightTrace.entry(player.clone().expand(path[5]),from,step,step.length());
                    int event=Blood.combat_flight(style,wall,target,path,hit);
                    if(event==0) break;
                    if(event==2) { require(tick>1,"instant contact"); contacts++; }
                    if(event==3) stops++;
                }
                require(tick<36 && contacts==(scenario==0?1:0) && stops==(scenario==2?1:0),
                        "style "+style+" scenario "+scenario+" contacts "+contacts+" stops "+stops);
            }
        }
        System.out.println("HollowHours flight OK, six launch sockets, hits, sidesteps and thin cover");
    }
}
