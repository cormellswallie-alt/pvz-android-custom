// SPDX-License-Identifier: LGPL-3.0-or-later
// Use SDL3 on an X11 test display with Vulkan (e.g. Mesa lavapipe).
#include "graphics/GLInterface.h"
#include "graphics/VkRenderer.h"
#include <SDL3/SDL.h>
#include <X11/Xlib.h>
#include <X11/Xutil.h>
#include <cstdio>
#include <cstdlib>
#include <cassert>
#include <cmath>
using namespace Sexy;
namespace V = Sexy::Vulkan;
int main() {
    if (!SDL_Init(SDL_INIT_VIDEO)) {fprintf(stderr,"SDL: %s\n",SDL_GetError());return 1;}
    SDL_Window* window=SDL_CreateWindow("VkRenderer smoke",160,100,SDL_WINDOW_VULKAN);
    if (std::getenv("PVZ_TEST_NO_VULKAN")) {
        if ((window && V::start(window,160,100,1)) || V::active()) return 6;
        if (window) SDL_DestroyWindow(window);
        window=SDL_CreateWindow("fallback",160,100,0);
        if (!window) return 7;
        SDL_DestroyWindow(window); SDL_Quit();
        puts("PASS: initialization failure returns control without an active renderer");
        return 0;
    }
    if(!window) {fprintf(stderr,"Window: %s\n",SDL_GetError());return 2;}
    if(!V::start(window,160,100,1)) return 3;
    auto props=SDL_GetWindowProperties(window);
    auto* d=static_cast<Display*>(SDL_GetPointerProperty(props,SDL_PROP_WINDOW_X11_DISPLAY_POINTER,nullptr));
    auto win=SDL_GetNumberProperty(props,SDL_PROP_WINDOW_X11_WINDOW_NUMBER,0);
    if (!d || !win) return 4;
    uint32_t red=0xff0000ff, green=0xff00ff00, blue=0xffff0000, out=0;
    const uint32_t halfRed=0x800000ff;
    auto translucent=V::upload(0,1,1,&halfRed,false);
    uint32_t tex[10]{};
    for(int i=0;i<10;i++) tex[i]=V::upload(0,1,1,(i%2?&green:&red),false);
    assert(V::read(tex[0],1,1,&out) && out==red);
    auto sprite=[](float x,float y,float w,float h,uint32_t id, bool add=false,int mode=0,bool particle=false){
        V::Sprite s{{w,0,0,h},{x,y},0xffffffff,0,{0,0,1,1},{.5f,.5f,.5f,.5f}};
        if(particle){s.axis[1]=h;s.axis[2]=1.57079632679f;s.axis[3]=0;}
        V::sprite(s,id,add,true,true,mode,particle);
    };
    for(int frame=0;frame<6;++frame){
        if(frame==2) {tex[0]=V::upload(tex[0],1,1,&blue,false);V::setVsync(2);}
        if(frame==3) V::setVsync(1);
        for(int i=0;i<10;++i) sprite(8+i*16,12,7,10,tex[i],false,i%4);
        sprite(20,42,10,10,tex[2]);sprite(20,42,8,8,tex[1],true);
        sprite(50,42,10,10,tex[2]);sprite(50,42,8,8,tex[1]);
        sprite(80,42,12,4,tex[1],false,0,true);
        GLVertex triangle[]={{100,30,0,blue},{125,30,0,blue},{100,55,0,blue}};
        V::draw(triangle,3,false,0,0,false,false,0);
        sprite(55,77,10,10,tex[1]);sprite(55,77,10,10,translucent);
        sprite(80,77,10,10,tex[1]);sprite(80,77,10,10,translucent,true);
        // Two triangles from one legacy mixed-mode draw.
        sprite(120,77,27,10,tex[1]);
        GLVertex mixed[]={{95,68,0,halfRed},{115,68,0,halfRed},{95,86,0,halfRed},
                         {122,68,1,halfRed},{146,68,1,halfRed},{122,86,1,halfRed}};
        V::draw(mixed,6,false,0,2,false,false,0);
        // Cross the parallel recording threshold, checking final draw order.
        for(int i=0;i<70;++i) sprite(30,77,10,10,tex[2+i%2],i%2);
        V::present(); SDL_PumpEvents(); SDL_Delay(60); XSync(d,False);
        assert(V::read(tex[0],1,1,&out) && out==(frame<2?red:blue));
        XImage* screen=XGetImage(d,win,0,0,160,100,AllPlanes,ZPixmap); assert(screen);
        auto check=[&](int x,int y,unsigned rgb){auto actual=XGetPixel(screen,x,y)&0xffffff;
            if(actual!=rgb){fprintf(stderr,"Frame %d pixel(%d,%d): expected %06x got %06lx\n",frame,x,y,rgb,actual); exit(5);}};
        for(int i=0;i<10;++i) check(8+i*16,12,i%2?0x00ff00:(i==0 && frame>=2?0x0000ff:0xff0000));
        check(20,42,0xffff00);check(50,42,0x00ff00);check(80,51,0x00ff00);check(89,42,0);check(105,35,0x0000ff);check(30,77,0xffff00);
        check(55,77,0x807f00);check(80,77,0x80ff00);check(99,73,0x807f00);check(126,73,0x80ff00);
        XDestroyImage(screen);
    }
    for (auto id:tex) V::release(id);
    V::release(translucent);
    V::present(); V::present(); V::present();
    V::shutdown();assert(!V::active());
    SDL_DestroyWindow(window);SDL_Quit();
    puts("PASS: 6 rendered frames + 3 idle frames, 120 pixel checks, 7 texture reads, multi-threaded submission");
}
