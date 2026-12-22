// SPDX-License-Identifier: LGPL-3.0-or-later
#ifdef PVZP_VULKAN
#include "VkRenderer.h"
#include "GLInterface.h"
#include <vulkan/vulkan.h>
#include <SDL3/SDL.h>
#include <SDL3/SDL_vulkan.h>
#include <algorithm>
#include <array>
#include <atomic>
#include <cstring>
#include <map>
#include <memory>
#include <stdexcept>
#include <thread>
#include <condition_variable>
#include <mutex>
#include <unordered_map>
#include <vector>

namespace Sexy::Vulkan {
namespace {
const uint32_t spriteCode[] =
#include "sprite.vert.inc"
;
const uint32_t meshCode[] =
#include "mesh.vert.inc"
;
const uint32_t fragCode[] =
#include "scene.frag.inc"
;
const uint32_t particleCode[] =
#include "particles.comp.inc"
;
void check(VkResult result, const char* op) {
    if (result != VK_SUCCESS) throw std::runtime_error(std::string(op)+" failed: "+std::to_string(result));
}
#define VK_TRY(call) check((call), #call)
struct Buffer {
    VkBuffer handle{};
    VkDeviceMemory memory{};
    char* data{};
    VkDeviceSize size{};
};
struct Block {
    VkDeviceMemory memory{};
    uint32_t type{};
    VkDeviceSize size{};
    std::map<VkDeviceSize,VkDeviceSize> free;
};
struct Texture {
    VkImage image{};
    VkImageView view{};
    Block* block{};
    VkDeviceSize offset{}, size{}, stage{};
    uint32_t w{}, h{};
    bool repeat{}, pending{};
};
struct Slot { Texture* tex{}; bool linear{}; bool operator==(const Slot&) const = default; };
enum Kind { Quad, Triangles, LineStrip };
struct Batch {
    Kind kind;
    uint32_t first, count{};
    std::array<Slot,8> slots{};
    uint32_t used{};
    int blendMode{};
    VkDescriptorSet set{};
};
struct Frame {
    VkFence fence{};
    VkSemaphore acquired{};
    VkCommandPool pool[2]{};
    VkCommandBuffer primary{}, secondary[2]{};
    VkDescriptorPool descriptors{};
    size_t capacity{};
    Buffer instances, mesh, staging;
    std::vector<std::unique_ptr<Texture>> retired;
};
struct Target {
    VkImageView view{};
    VkFramebuffer framebuffer{};
    VkSemaphore complete{}; // Presentation releases this semaphore when this image is reacquired.
};
struct MeshVertex { float x,y; uint32_t flags,color; float u,v,bounds[4]; };
static_assert(sizeof(MeshVertex)==40);
struct Renderer {
    SDL_Window* window{};
    VkInstance instance{};
    VkPhysicalDevice gpu{};
    VkPhysicalDeviceMemoryProperties memory{};
    VkPhysicalDeviceProperties props{};
    uint32_t family{}, nextId{1}, serial{};
    VkDevice dev{};
    VkQueue queue{};
    VkSurfaceKHR surface{};
    VkSurfaceFormatKHR format{};
    VkSwapchainKHR chain{};
    VkExtent2D extent{};
    VkRenderPass pass{};
    VkPipeline pipelines[3][3]{}, compute{};
    VkDescriptorSetLayout images{}, storage{};
    VkPipelineLayout graphicsLayout{}, computeLayout{};
    VkSampler samplers[4]{};
    std::vector<Target> targets;
    Frame frames[2];
    std::vector<std::unique_ptr<Block>> blocks;
    std::unordered_map<uint32_t,std::unique_ptr<Texture>> textures;
    std::vector<std::unique_ptr<Texture>> retired;
    std::vector<Texture*> pending;
    std::vector<uint8_t> pixels;
    std::vector<Sprite> sprites;
    std::vector<MeshVertex> vertices;
    std::vector<Batch> draws;
    uint32_t particleStart{~0u}, particleEnd{};
    int mode{};
    float logical[2]{}, scale[2]{};
    VkViewport area{};
    int requestedWidth{}, requestedHeight{};
    bool dirty{}, lostSurface{};
    std::thread worker;
    std::condition_variable wake;
    std::mutex mutex;
    bool stop{}, busy{};
    std::exception_ptr workerError;
    uint32_t workerEnd{}, target{};
    Frame* current{};

    ~Renderer();
    void init();
    void recreate();
    void clearChain();
    void setupPipelines();
    void descriptors(Frame& f, VkDescriptorSet& particles);
    void record(int index, size_t start, size_t end);
    void submit();
    void workerLoop();
    void transfers(VkCommandBuffer cmd, Frame& f);
    void resetScene();
    void readPixels(Texture& t, uint32_t* out);
    void destroy(Texture& t);
    uint32_t createTexture(int w,int h,const uint32_t* rgba,bool repeat);
    uint32_t select(Kind kind, uint32_t id, bool linear, bool clamp, int sharp, uint32_t count, int blendMode);
    uint32_t type(uint32_t bits, VkMemoryPropertyFlags flags) {
        for(uint32_t i=0;i<memory.memoryTypeCount;++i)
            if ((bits & (1u<<i)) && (memory.memoryTypes[i].propertyFlags & flags)==flags) return i;
        throw std::runtime_error("missing compatible Vulkan memory type");
    }
    void freeBuffer(Buffer& b) {
        if (b.data) vkUnmapMemory(dev,b.memory);
        vkDestroyBuffer(dev,b.handle,nullptr);
        vkFreeMemory(dev,b.memory,nullptr);
        b={};
    }
    void reserve(Buffer& b,VkDeviceSize bytes,VkBufferUsageFlags usage) {
        if (bytes<=b.size) return;
        freeBuffer(b);
        VkBufferCreateInfo info{VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO};
        info.size=std::max<VkDeviceSize>(65536, (bytes+65535)&~VkDeviceSize(65535));
        info.usage=usage;
        VK_TRY(vkCreateBuffer(dev,&info,nullptr,&b.handle));
        VkMemoryRequirements req;
        vkGetBufferMemoryRequirements(dev,b.handle,&req);
        VkMemoryAllocateInfo alloc{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
        alloc.allocationSize=req.size;
        alloc.memoryTypeIndex=type(req.memoryTypeBits,VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT|VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
        VK_TRY(vkAllocateMemory(dev,&alloc,nullptr,&b.memory));
        VK_TRY(vkBindBufferMemory(dev,b.handle,b.memory,0));
        void* data{};
        VK_TRY(vkMapMemory(dev,b.memory,0,VK_WHOLE_SIZE,0,&data));
        b.data=static_cast<char*>(data); b.size=info.size;
    }
};
std::unique_ptr<Renderer> renderer;
std::atomic_bool running{};
VkImageView imageView(VkDevice dev,VkImage image,VkFormat format) {
    VkImageViewCreateInfo view{VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO};
    view.image=image; view.viewType=VK_IMAGE_VIEW_TYPE_2D; view.format=format;
    view.subresourceRange={VK_IMAGE_ASPECT_COLOR_BIT,0,1,0,1};
    VkImageView result{};
    VK_TRY(vkCreateImageView(dev,&view,nullptr,&result));
    return result;
}
void Renderer::init() {
    VkInstanceCreateInfo ci{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
    ci.ppEnabledExtensionNames=SDL_Vulkan_GetInstanceExtensions(&ci.enabledExtensionCount);
    if (!ci.ppEnabledExtensionNames) throw std::runtime_error(SDL_GetError());
    VK_TRY(vkCreateInstance(&ci,nullptr,&instance));
    if (!SDL_Vulkan_CreateSurface(window,instance,nullptr,&surface)) throw std::runtime_error(SDL_GetError());
    uint32_t n=0;
    VK_TRY(vkEnumeratePhysicalDevices(instance,&n,nullptr));
    std::vector<VkPhysicalDevice> gpus(n);
    VK_TRY(vkEnumeratePhysicalDevices(instance,&n,gpus.data()));
    for(auto pd:gpus) {
        vkGetPhysicalDeviceQueueFamilyProperties(pd,&n,nullptr);
        std::vector<VkQueueFamilyProperties> qs(n);
        vkGetPhysicalDeviceQueueFamilyProperties(pd,&n,qs.data());
        for(uint32_t i=0;i<n;++i) {
            constexpr auto required=VK_QUEUE_GRAPHICS_BIT|VK_QUEUE_COMPUTE_BIT;
            VkBool32 supported{};
            if ((qs[i].queueFlags & required)==required &&
                vkGetPhysicalDeviceSurfaceSupportKHR(pd,i,surface,&supported)==VK_SUCCESS && supported) {
                gpu=pd; family=i; break;
            }
        }
        if (gpu) break;
    }
    if (!gpu) throw std::runtime_error("no graphics/compute/present queue");
    vkGetPhysicalDeviceMemoryProperties(gpu,&memory);
    vkGetPhysicalDeviceProperties(gpu,&props);
    float priority=1;
    VkDeviceQueueCreateInfo q{VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO};
    q.queueFamilyIndex=family; q.queueCount=1; q.pQueuePriorities=&priority;
    const char* swap=VK_KHR_SWAPCHAIN_EXTENSION_NAME;
    VkDeviceCreateInfo di{VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO};
    di.queueCreateInfoCount=1; di.pQueueCreateInfos=&q; di.enabledExtensionCount=1; di.ppEnabledExtensionNames=&swap;
    VK_TRY(vkCreateDevice(gpu,&di,nullptr,&dev));
    vkGetDeviceQueue(dev,family,0,&queue);
    for(auto& f:frames) {
        VkFenceCreateInfo fi{VK_STRUCTURE_TYPE_FENCE_CREATE_INFO}; fi.flags=VK_FENCE_CREATE_SIGNALED_BIT;
        VK_TRY(vkCreateFence(dev,&fi,nullptr,&f.fence));
        VkSemaphoreCreateInfo si{VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO};
        VK_TRY(vkCreateSemaphore(dev,&si,nullptr,&f.acquired));
        for(int i=0;i<2;++i) {
            VkCommandPoolCreateInfo pi{VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO};
            pi.queueFamilyIndex=family; pi.flags=VK_COMMAND_POOL_CREATE_TRANSIENT_BIT;
            VK_TRY(vkCreateCommandPool(dev,&pi,nullptr,&f.pool[i]));
            VkCommandBufferAllocateInfo ai{VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO};
            ai.commandPool=f.pool[i]; ai.commandBufferCount=1;
            if (i==0) VK_TRY(vkAllocateCommandBuffers(dev,&ai,&f.primary));
            ai.level=VK_COMMAND_BUFFER_LEVEL_SECONDARY;
            VK_TRY(vkAllocateCommandBuffers(dev,&ai,&f.secondary[i]));
        }
    }
    for(int i=0;i<4;++i) {
        VkSamplerCreateInfo info{VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO};
        info.minFilter=info.magFilter=(i&1)?VK_FILTER_LINEAR:VK_FILTER_NEAREST;
        info.addressModeU=info.addressModeV=info.addressModeW=(i&2)?VK_SAMPLER_ADDRESS_MODE_REPEAT:VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
        VK_TRY(vkCreateSampler(dev,&info,nullptr,&samplers[i]));
    }
    VK_TRY(vkGetPhysicalDeviceSurfaceFormatsKHR(gpu,surface,&n,nullptr));
    std::vector<VkSurfaceFormatKHR> formats(n);
    VK_TRY(vkGetPhysicalDeviceSurfaceFormatsKHR(gpu,surface,&n,formats.data()));
    for (auto f:formats) {
        if (f.format==VK_FORMAT_UNDEFINED) f.format=VK_FORMAT_R8G8B8A8_UNORM;
        if ((f.format==VK_FORMAT_R8G8B8A8_UNORM || f.format==VK_FORMAT_B8G8R8A8_UNORM) &&
            f.colorSpace==VK_COLOR_SPACE_SRGB_NONLINEAR_KHR) { format=f; break; }
    }
    if (!format.format) throw std::runtime_error("missing 8-bit UNORM swapchain");
    setupPipelines();
    recreate();
    uint32_t white=0xffffffff;
    createTexture(1,1,&white,false);
    worker=std::thread(&Renderer::workerLoop,this);
    SDL_Log("Vulkan ready: %s",props.deviceName);
}
void Renderer::clearChain() {
    for (auto& t:targets) {
        vkDestroyFramebuffer(dev,t.framebuffer,nullptr);
        vkDestroyImageView(dev,t.view,nullptr);
        vkDestroySemaphore(dev,t.complete,nullptr);
    }
    targets.clear();
    vkDestroySwapchainKHR(dev,chain,nullptr); chain={};
}
void Renderer::recreate() {
    VK_TRY(vkDeviceWaitIdle(dev));
    clearChain();
    if (lostSurface) {
        SDL_Vulkan_DestroySurface(instance,surface,nullptr); surface={};
        if (!SDL_Vulkan_CreateSurface(window,instance,nullptr,&surface)) throw std::runtime_error(SDL_GetError());
        lostSurface=false;
    }
    VkSurfaceCapabilitiesKHR caps{};
    auto result=vkGetPhysicalDeviceSurfaceCapabilitiesKHR(gpu,surface,&caps);
    if (result==VK_ERROR_SURFACE_LOST_KHR) lostSurface=true;
    VK_TRY(result);
    extent=caps.currentExtent;
    if (extent.width==UINT32_MAX) {
        int w,h;
        if (!SDL_GetWindowSizeInPixels(window,&w,&h)) throw std::runtime_error(SDL_GetError());
        extent.width=std::clamp(uint32_t(w),caps.minImageExtent.width,caps.maxImageExtent.width);
        extent.height=std::clamp(uint32_t(h),caps.minImageExtent.height,caps.maxImageExtent.height);
    }
    if (!extent.width || !extent.height) throw std::runtime_error("empty surface");
    VkSwapchainCreateInfoKHR ci{VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR};
    ci.surface=surface; ci.imageFormat=format.format; ci.imageColorSpace=format.colorSpace;
    ci.imageExtent=extent; ci.imageArrayLayers=1; ci.imageUsage=VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
    ci.minImageCount=caps.minImageCount+1;
    if (caps.maxImageCount) ci.minImageCount=std::min(ci.minImageCount,caps.maxImageCount);
    ci.preTransform=(caps.supportedTransforms&VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR)?VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR:caps.currentTransform;
    ci.compositeAlpha=static_cast<VkCompositeAlphaFlagBitsKHR>(caps.supportedCompositeAlpha & -caps.supportedCompositeAlpha);
    ci.clipped=VK_TRUE;
    uint32_t n{};
    VK_TRY(vkGetPhysicalDeviceSurfacePresentModesKHR(gpu,surface,&n,nullptr));
    std::vector<VkPresentModeKHR> modes(n);
    VK_TRY(vkGetPhysicalDeviceSurfacePresentModesKHR(gpu,surface,&n,modes.data()));
    auto has=[&](auto m){return std::find(modes.begin(),modes.end(),m)!=modes.end();};
    ci.presentMode=VK_PRESENT_MODE_FIFO_KHR;
    if (mode==0 && has(VK_PRESENT_MODE_MAILBOX_KHR)) ci.presentMode=VK_PRESENT_MODE_MAILBOX_KHR;
    else if (mode==0 && has(VK_PRESENT_MODE_IMMEDIATE_KHR)) ci.presentMode=VK_PRESENT_MODE_IMMEDIATE_KHR;
    else if (mode==2 && has(VK_PRESENT_MODE_FIFO_RELAXED_KHR)) ci.presentMode=VK_PRESENT_MODE_FIFO_RELAXED_KHR;
    auto created=vkCreateSwapchainKHR(dev,&ci,nullptr,&chain);
    if (created==VK_ERROR_SURFACE_LOST_KHR) lostSurface=true;
    VK_TRY(created);
    VK_TRY(vkGetSwapchainImagesKHR(dev,chain,&n,nullptr));
    std::vector<VkImage> swapImages(n);
    VK_TRY(vkGetSwapchainImagesKHR(dev,chain,&n,swapImages.data()));
    targets.resize(n);
    for(uint32_t i=0;i<n;++i) {
        auto& t=targets[i];
        t.view=imageView(dev,swapImages[i],format.format);
        VkFramebufferCreateInfo fb{VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO};
        fb.renderPass=pass; fb.attachmentCount=1; fb.pAttachments=&t.view;
        fb.width=extent.width; fb.height=extent.height; fb.layers=1;
        VK_TRY(vkCreateFramebuffer(dev,&fb,nullptr,&t.framebuffer));
        VkSemaphoreCreateInfo si{VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO};
        VK_TRY(vkCreateSemaphore(dev,&si,nullptr,&t.complete));
    }
    dirty=false;
}
void Renderer::setupPipelines() {
    VkAttachmentDescription color{};
    color.format=format.format; color.samples=VK_SAMPLE_COUNT_1_BIT;
    color.loadOp=VK_ATTACHMENT_LOAD_OP_CLEAR; color.storeOp=VK_ATTACHMENT_STORE_OP_STORE;
    color.stencilLoadOp=VK_ATTACHMENT_LOAD_OP_DONT_CARE; color.stencilStoreOp=VK_ATTACHMENT_STORE_OP_DONT_CARE;
    color.finalLayout=VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
    VkAttachmentReference ref{0,VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL};
    VkSubpassDescription sub{};
    sub.pipelineBindPoint=VK_PIPELINE_BIND_POINT_GRAPHICS; sub.colorAttachmentCount=1; sub.pColorAttachments=&ref;
    VkSubpassDependency dep{};
    dep.srcSubpass=VK_SUBPASS_EXTERNAL;
    dep.srcStageMask=dep.dstStageMask=VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
    dep.dstAccessMask=VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT|VK_ACCESS_COLOR_ATTACHMENT_READ_BIT;
    VkRenderPassCreateInfo rp{VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO};
    rp.attachmentCount=1; rp.pAttachments=&color; rp.subpassCount=1; rp.pSubpasses=&sub;
    rp.dependencyCount=1; rp.pDependencies=&dep;
    VK_TRY(vkCreateRenderPass(dev,&rp,nullptr,&pass));
    auto layout=[&](VkDescriptorSetLayout& set,VkPipelineLayout& pipe,VkDescriptorType type,uint32_t count,VkShaderStageFlags stage){
        VkDescriptorSetLayoutBinding bind{0,type,count,stage,nullptr};
        VkDescriptorSetLayoutCreateInfo li{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
        li.bindingCount=1; li.pBindings=&bind;
        VK_TRY(vkCreateDescriptorSetLayout(dev,&li,nullptr,&set));
        VkPushConstantRange range{stage==VK_SHADER_STAGE_COMPUTE_BIT?stage:stage|VK_SHADER_STAGE_VERTEX_BIT,0,16};
        VkPipelineLayoutCreateInfo pi{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
        pi.setLayoutCount=1; pi.pSetLayouts=&set; pi.pushConstantRangeCount=1; pi.pPushConstantRanges=&range;
        VK_TRY(vkCreatePipelineLayout(dev,&pi,nullptr,&pipe));
    };
    layout(images,graphicsLayout,VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER,8,VK_SHADER_STAGE_FRAGMENT_BIT);
    layout(storage,computeLayout,VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,1,VK_SHADER_STAGE_COMPUTE_BIT);
    struct Modules {
        VkDevice device;
        VkShaderModule modules[4]{};
        ~Modules(){ for(auto m:modules) vkDestroyShaderModule(device,m,nullptr); }
    } shaders{dev};
    auto shader=[&](int i,const auto& code, VkShaderStageFlagBits stage){
        VkShaderModuleCreateInfo mi{VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO};
        mi.pCode=code; mi.codeSize=sizeof(code);
        VK_TRY(vkCreateShaderModule(dev,&mi,nullptr,&shaders.modules[i]));
        VkPipelineShaderStageCreateInfo s{VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO};
        s.stage=stage; s.module=shaders.modules[i]; s.pName="main";
        return s;
    };
    VkComputePipelineCreateInfo cp{VK_STRUCTURE_TYPE_COMPUTE_PIPELINE_CREATE_INFO};
    cp.stage=shader(0,particleCode,VK_SHADER_STAGE_COMPUTE_BIT); cp.layout=computeLayout;
    VK_TRY(vkCreateComputePipelines(dev,VK_NULL_HANDLE,1,&cp,nullptr,&compute));
    VkPipelineShaderStageCreateInfo stages[]{shader(1,spriteCode,VK_SHADER_STAGE_VERTEX_BIT),shader(2,fragCode,VK_SHADER_STAGE_FRAGMENT_BIT)};
    auto meshStage=shader(3,meshCode,VK_SHADER_STAGE_VERTEX_BIT);
    constexpr auto v4=VK_FORMAT_R32G32B32A32_SFLOAT, v2=VK_FORMAT_R32G32_SFLOAT;
    VkVertexInputAttributeDescription quad[]={{0,0,v4,0},{1,0,v2,16},{2,0,VK_FORMAT_R8G8B8A8_UNORM,24},
        {3,0,VK_FORMAT_R32_UINT,28},{4,0,v4,32},{5,0,v4,48}};
    VkVertexInputAttributeDescription mesh[]={{0,0,v2,0},{1,0,VK_FORMAT_R32_UINT,8},{2,0,VK_FORMAT_R8G8B8A8_UNORM,12},{3,0,v2,16},{4,0,v4,24}};
    VkVertexInputBindingDescription binding{0,sizeof(Sprite),VK_VERTEX_INPUT_RATE_INSTANCE};
    VkPipelineVertexInputStateCreateInfo vi{VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO};
    vi.vertexBindingDescriptionCount=1; vi.pVertexBindingDescriptions=&binding;
    vi.vertexAttributeDescriptionCount=6; vi.pVertexAttributeDescriptions=quad;
    VkPipelineInputAssemblyStateCreateInfo ia{VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO};
    VkPipelineViewportStateCreateInfo vp{VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO};
    vp.viewportCount=vp.scissorCount=1;
    VkPipelineRasterizationStateCreateInfo rs{VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO};
    rs.lineWidth=1;
    VkPipelineMultisampleStateCreateInfo ms{VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO};
    ms.rasterizationSamples=VK_SAMPLE_COUNT_1_BIT;
    VkPipelineColorBlendAttachmentState blend{};
    blend.blendEnable=VK_TRUE; blend.colorWriteMask=15;
    VkPipelineColorBlendStateCreateInfo cb{VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO};
    cb.attachmentCount=1; cb.pAttachments=&blend;
    VkDynamicState dyn[]={VK_DYNAMIC_STATE_VIEWPORT,VK_DYNAMIC_STATE_SCISSOR};
    VkPipelineDynamicStateCreateInfo ds{VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO};
    ds.dynamicStateCount=2; ds.pDynamicStates=dyn;
    VkGraphicsPipelineCreateInfo pi{VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO};
    pi.stageCount=2; pi.pStages=stages; pi.pVertexInputState=&vi; pi.pInputAssemblyState=&ia;
    pi.pViewportState=&vp; pi.pRasterizationState=&rs; pi.pMultisampleState=&ms; pi.pColorBlendState=&cb;
    pi.pDynamicState=&ds; pi.layout=graphicsLayout; pi.renderPass=pass;
    for(int i=0;i<3;++i) {
        ia.topology=i==Quad ? VK_PRIMITIVE_TOPOLOGY_TRIANGLE_STRIP :
            i==Triangles ? VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST : VK_PRIMITIVE_TOPOLOGY_LINE_STRIP;
        if (i!=Quad) {
            stages[0]=meshStage;
            vi.vertexAttributeDescriptionCount=5; vi.pVertexAttributeDescriptions=mesh;
            binding={0,sizeof(MeshVertex),VK_VERTEX_INPUT_RATE_VERTEX};
        }
        for (int blendMode=0; blendMode<3; ++blendMode) {
            blend.srcColorBlendFactor = blendMode == 2 ? VK_BLEND_FACTOR_ONE : VK_BLEND_FACTOR_SRC_ALPHA;
            blend.dstColorBlendFactor = blendMode == 1 ? VK_BLEND_FACTOR_ONE : VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA;
            blend.srcAlphaBlendFactor = blendMode == 2 ? VK_BLEND_FACTOR_ONE : VK_BLEND_FACTOR_SRC_ALPHA;
            blend.dstAlphaBlendFactor = blendMode == 1 ? VK_BLEND_FACTOR_ONE : VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA;
            VK_TRY(vkCreateGraphicsPipelines(dev,VK_NULL_HANDLE,1,&pi,nullptr,&pipelines[i][blendMode]));
        }
    }
}
uint32_t Renderer::createTexture(int w,int h,const uint32_t* rgba,bool repeat) {
    uint32_t id=nextId++;
    auto& t=*textures.emplace(id,std::make_unique<Texture>()).first->second;
    t.w=w; t.h=h; t.repeat=repeat;
    VkImageCreateInfo im{VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO};
    im.imageType=VK_IMAGE_TYPE_2D; im.format=VK_FORMAT_R8G8B8A8_UNORM; im.extent={t.w,t.h,1};
    im.mipLevels=im.arrayLayers=1; im.samples=VK_SAMPLE_COUNT_1_BIT;
    im.usage=VK_IMAGE_USAGE_SAMPLED_BIT|VK_IMAGE_USAGE_TRANSFER_SRC_BIT|VK_IMAGE_USAGE_TRANSFER_DST_BIT;
    VK_TRY(vkCreateImage(dev,&im,nullptr,&t.image));
    VkMemoryRequirements req;
    vkGetImageMemoryRequirements(dev,t.image,&req);
    uint32_t index=type(req.memoryTypeBits,VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
    // Pool optimal-tiled images separately from host-visible frame buffers.
    auto take=[&](Block& b) {
        if (b.type!=index) return false;
        for(auto [offset,size]:b.free) {
            auto aligned=(offset+req.alignment-1)&~(req.alignment-1);
            auto end=aligned+req.size;
            if (end>offset+size) continue;
            b.free.erase(offset);
            if (aligned>offset) b.free[offset]=aligned-offset;
            if (end<offset+size) b.free[end]=offset+size-end;
            t.block=&b; t.offset=aligned; t.size=req.size;
            return true;
        }
        return false;
    };
    for(auto& block:blocks) if (take(*block)) break;
    if (!t.block) {
        auto& b=*blocks.emplace_back(std::make_unique<Block>());
        VkMemoryAllocateInfo alloc{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
        alloc.memoryTypeIndex=b.type=index;
        alloc.allocationSize=b.size=std::max<VkDeviceSize>(req.size,8*1024*1024);
        VK_TRY(vkAllocateMemory(dev,&alloc,nullptr,&b.memory));
        b.free[0]=b.size; take(b);
    }
    VK_TRY(vkBindImageMemory(dev,t.image,t.block->memory,t.offset));
    t.view=imageView(dev,t.image,im.format);
    t.stage=pixels.size(); t.pending=true;
    const auto* src=reinterpret_cast<const uint8_t*>(rgba);
    pixels.insert(pixels.end(),src,src+size_t(w)*h*4);
    pending.push_back(&t);
    return id;
}
void Renderer::destroy(Texture& t) {
    vkDestroyImageView(dev,t.view,nullptr);
    vkDestroyImage(dev,t.image,nullptr);
    if (!t.block) return;
    auto& ranges=t.block->free;
    VkDeviceSize offset=t.offset, size=t.size;
    auto next=ranges.lower_bound(offset);
    if (next!=ranges.begin()) {
        auto prev=std::prev(next);
        if(prev->first+prev->second==offset){ offset=prev->first; size+=prev->second; ranges.erase(prev); }
    }
    if(next!=ranges.end() && offset+size==next->first){ size+=next->second; ranges.erase(next); }
    ranges[offset]=size;
}
VkImageMemoryBarrier barrier(Texture& t,VkImageLayout old,VkImageLayout next,VkAccessFlags src,VkAccessFlags dst) {
    VkImageMemoryBarrier b{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
    b.srcAccessMask=src; b.dstAccessMask=dst; b.oldLayout=old; b.newLayout=next;
    b.srcQueueFamilyIndex=b.dstQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;
    b.image=t.image; b.subresourceRange={VK_IMAGE_ASPECT_COLOR_BIT,0,1,0,1};
    return b;
}
void Renderer::transfers(VkCommandBuffer cmd,Frame& f) {
    if (pending.empty()) return;
    reserve(f.staging,pixels.size(),VK_BUFFER_USAGE_TRANSFER_SRC_BIT);
    memcpy(f.staging.data,pixels.data(),pixels.size());
    std::vector<VkImageMemoryBarrier> barriers;
    barriers.reserve(pending.size());
    for(auto* t:pending) barriers.push_back(barrier(*t,VK_IMAGE_LAYOUT_UNDEFINED,VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,0,VK_ACCESS_TRANSFER_WRITE_BIT));
    vkCmdPipelineBarrier(cmd,VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,VK_PIPELINE_STAGE_TRANSFER_BIT,0,0,nullptr,0,nullptr,barriers.size(),barriers.data());
    barriers.clear();
    for(auto* t:pending) {
        VkBufferImageCopy region{}; region.bufferOffset=t->stage;
        region.imageSubresource={VK_IMAGE_ASPECT_COLOR_BIT,0,0,1}; region.imageExtent={t->w,t->h,1};
        vkCmdCopyBufferToImage(cmd,f.staging.handle,t->image,VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,1,&region);
        barriers.push_back(barrier(*t,VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,VK_ACCESS_TRANSFER_WRITE_BIT,VK_ACCESS_SHADER_READ_BIT));
    }
    vkCmdPipelineBarrier(cmd,VK_PIPELINE_STAGE_TRANSFER_BIT,VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,0,0,nullptr,0,nullptr,barriers.size(),barriers.data());
}
void Renderer::readPixels(Texture& t,uint32_t* out) {
    size_t bytes=size_t(t.w)*t.h*4;
    if (t.pending) {memcpy(out,pixels.data()+t.stage,bytes);return;}
    // Rare recovery of purged CPU pixels. Ordered on the graphics queue, outside a render pass.
    Frame& f=frames[serial%2];
    VK_TRY(vkWaitForFences(dev,1,&f.fence,VK_TRUE,UINT64_MAX));
    VK_TRY(vkResetCommandPool(dev,f.pool[0],0));
    Buffer readback;
    try {
        reserve(readback,bytes,VK_BUFFER_USAGE_TRANSFER_DST_BIT);
        auto cmd=f.primary;
        VkCommandBufferBeginInfo bi{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
        VK_TRY(vkBeginCommandBuffer(cmd,&bi));
        auto b=barrier(t,VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,VK_ACCESS_SHADER_READ_BIT|VK_ACCESS_TRANSFER_WRITE_BIT,VK_ACCESS_TRANSFER_READ_BIT);
        vkCmdPipelineBarrier(cmd,VK_PIPELINE_STAGE_ALL_COMMANDS_BIT,VK_PIPELINE_STAGE_TRANSFER_BIT,0,0,nullptr,0,nullptr,1,&b);
        VkBufferImageCopy copy{};
        copy.imageSubresource={VK_IMAGE_ASPECT_COLOR_BIT,0,0,1}; copy.imageExtent={t.w,t.h,1};
        vkCmdCopyImageToBuffer(cmd,t.image,VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,readback.handle,1,&copy);
        b=barrier(t,VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,VK_ACCESS_TRANSFER_READ_BIT,VK_ACCESS_SHADER_READ_BIT);
        VkMemoryBarrier host{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
        host.srcAccessMask=VK_ACCESS_TRANSFER_WRITE_BIT; host.dstAccessMask=VK_ACCESS_HOST_READ_BIT;
        vkCmdPipelineBarrier(cmd,VK_PIPELINE_STAGE_TRANSFER_BIT,VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT|VK_PIPELINE_STAGE_HOST_BIT,0,1,&host,0,nullptr,1,&b);
        VK_TRY(vkEndCommandBuffer(cmd));
        VkSubmitInfo sub{VK_STRUCTURE_TYPE_SUBMIT_INFO}; sub.commandBufferCount=1; sub.pCommandBuffers=&cmd;
        VK_TRY(vkQueueSubmit(queue,1,&sub,VK_NULL_HANDLE));
        VK_TRY(vkQueueWaitIdle(queue));
        memcpy(out,readback.data,bytes);
    } catch(...) {freeBuffer(readback);throw;}
    freeBuffer(readback);
}
uint32_t Renderer::select(Kind kind,uint32_t id,bool linear,bool clamp,int sharp,uint32_t count, int blendMode) {
    const Slot slot{textures.at(id).get(), linear && sharp!=3};
    const auto first=uint32_t(kind==Quad?sprites.size():vertices.size());
    if(draws.empty() || draws.back().kind!=kind || draws.back().blendMode!=blendMode || kind==LineStrip) {
        Batch fresh{}; fresh.kind=kind; fresh.first=first; fresh.blendMode=blendMode; draws.push_back(fresh);
    }
    auto* b=&draws.back();
    uint32_t i=0;
    while(i<b->used && !(b->slots[i]==slot)) ++i;
    if(i==8) { Batch fresh{}; fresh.kind=kind; fresh.first=first; fresh.blendMode=blendMode; draws.push_back(fresh); b=&draws.back(); i=0; }
    if(i==b->used) b->slots[b->used++]=slot;
    b->count+=count;
    return i|(clamp?16u:0u)|(slot.linear?uint32_t(sharp)<<5:0u);
}
void Renderer::descriptors(Frame& f,VkDescriptorSet& particles) {
    const uint32_t setCount=uint32_t(draws.size()+(particleEnd ? 1 : 0));
    if (f.capacity<setCount || !f.descriptors) {
        vkDestroyDescriptorPool(dev,f.descriptors,nullptr); f.descriptors={};
        uint32_t cap=std::max<uint32_t>(setCount+32,64);
        VkDescriptorPoolSize sizes[]={{VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER,cap*8},{VK_DESCRIPTOR_TYPE_STORAGE_BUFFER,1}};
        VkDescriptorPoolCreateInfo pool{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
        pool.maxSets=cap; pool.poolSizeCount=2; pool.pPoolSizes=sizes;
        VK_TRY(vkCreateDescriptorPool(dev,&pool,nullptr,&f.descriptors)); f.capacity=cap;
    } else VK_TRY(vkResetDescriptorPool(dev,f.descriptors,0));
    if (!setCount) return;
    std::vector<VkDescriptorSetLayout> layouts(draws.size(),images);
    if (particleEnd) layouts.push_back(storage);
    std::vector<VkDescriptorSet> sets(layouts.size());
    VkDescriptorSetAllocateInfo ai{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
    ai.descriptorPool=f.descriptors; ai.descriptorSetCount=uint32_t(layouts.size()); ai.pSetLayouts=layouts.data();
    VK_TRY(vkAllocateDescriptorSets(dev,&ai,sets.data()));
    std::vector<VkWriteDescriptorSet> writes;
    writes.reserve(draws.size()+1);
    std::vector<VkDescriptorImageInfo> infos(draws.size()*8);
    VkDescriptorBufferInfo buffer{f.instances.handle,0,std::max<VkDeviceSize>(1,sprites.size()*sizeof(Sprite))};
    for (size_t i=0;i<draws.size();++i) {
        auto& batch=draws[i]; batch.set=sets[i];
        for (uint32_t k=0;k<8;++k) {
            const Slot slot=batch.slots[k<batch.used?k:0];
            infos[i*8+k]={samplers[slot.tex->repeat*2+slot.linear],slot.tex->view,VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL};
        }
        VkWriteDescriptorSet w{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET};
        w.dstSet=sets[i]; w.descriptorType=VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
        w.dstBinding=0; w.descriptorCount=8; w.pImageInfo=&infos[i*8]; writes.push_back(w);
    }
    if (particleEnd) {
        particles=sets.back();
        VkWriteDescriptorSet w{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET};
        w.dstSet=particles; w.descriptorType=VK_DESCRIPTOR_TYPE_STORAGE_BUFFER; w.descriptorCount=1; w.pBufferInfo=&buffer;
        writes.push_back(w);
    }
    vkUpdateDescriptorSets(dev,uint32_t(writes.size()),writes.data(),0,nullptr);
}
void Renderer::workerLoop() {
    std::unique_lock lock(mutex);
    for(;;) {
        wake.wait(lock,[&]{return busy || stop;});
        if (stop) return;
        lock.unlock();
        try { record(1,workerEnd,draws.size()); } catch(...) { workerError=std::current_exception(); }
        lock.lock(); busy=false; wake.notify_one();
    }
}
void Renderer::record(int index,size_t start,size_t end) {
    auto cmd=current->secondary[index];
    VkCommandBufferInheritanceInfo inheritance{VK_STRUCTURE_TYPE_COMMAND_BUFFER_INHERITANCE_INFO};
    inheritance.renderPass=pass; inheritance.framebuffer=targets[target].framebuffer;
    VkCommandBufferBeginInfo bi{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
    bi.flags=VK_COMMAND_BUFFER_USAGE_RENDER_PASS_CONTINUE_BIT|VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
    bi.pInheritanceInfo=&inheritance;
    VK_TRY(vkBeginCommandBuffer(cmd,&bi));
    VkViewport vp=area;
    const float sx=float(extent.width)/requestedWidth, sy=float(extent.height)/requestedHeight;
    vp.x*=sx; vp.width*=sx; vp.y*=sy; vp.height*=sy;
    vkCmdSetViewport(cmd,0,1,&vp);
    VkRect2D clip{{int(vp.x),int(vp.y)},{uint32_t(vp.width),uint32_t(vp.height)}};
    vkCmdSetScissor(cmd,0,1,&clip);
    float constants[]{logical[0],logical[1],scale[0]*sx,scale[1]*sy};
    vkCmdPushConstants(cmd,graphicsLayout,VK_SHADER_STAGE_VERTEX_BIT|VK_SHADER_STAGE_FRAGMENT_BIT,0,sizeof(constants),constants);
    int previous=-1;
    for(size_t i=start;i<end;++i) {
        const auto& b=draws[i];
        const int pipelineKey = int(b.kind)*3 + b.blendMode;
        if (previous!=pipelineKey) {
            vkCmdBindPipeline(cmd,VK_PIPELINE_BIND_POINT_GRAPHICS,pipelines[b.kind][b.blendMode]);
            VkDeviceSize offset=0;
            VkBuffer stream=(b.kind==Quad ? current->instances : current->mesh).handle;
            vkCmdBindVertexBuffers(cmd,0,1,&stream,&offset);
            previous=pipelineKey;
        }
        vkCmdBindDescriptorSets(cmd,VK_PIPELINE_BIND_POINT_GRAPHICS,graphicsLayout,0,1,&b.set,0,nullptr);
        if (b.kind==Quad) vkCmdDraw(cmd,4,b.count,0,b.first);
        else vkCmdDraw(cmd,b.count,1,b.first,0);
    }
    VK_TRY(vkEndCommandBuffer(cmd));
}
void Renderer::resetScene() {
    sprites.clear(); vertices.clear(); draws.clear(); particleStart=~0u; particleEnd=0;
}
void Renderer::submit() {
    if (dirty || !chain) recreate();
    Frame& f=frames[serial%2]; current=&f;
    VK_TRY(vkWaitForFences(dev,1,&f.fence,VK_TRUE,UINT64_MAX));
    for(auto& t:f.retired) destroy(*t);
    if (!f.retired.empty()) {
        // Return fully idle slabs to the driver when resource packs or levels change.
        std::erase_if(blocks,[&](const auto& block) {
            if (block->free.size()!=1 || block->free.begin()->second!=block->size) return false;
            vkFreeMemory(dev,block->memory,nullptr); return true;
        });
        f.retired.clear();
    }
    if (f.staging.size > (8u<<20) && pixels.size() < f.staging.size/4) freeBuffer(f.staging);
    for (auto pool:f.pool) VK_TRY(vkResetCommandPool(dev,pool,0));
    reserve(f.instances,sprites.size()*sizeof(Sprite),VK_BUFFER_USAGE_VERTEX_BUFFER_BIT|VK_BUFFER_USAGE_STORAGE_BUFFER_BIT);
    reserve(f.mesh,vertices.size()*sizeof(MeshVertex),VK_BUFFER_USAGE_VERTEX_BUFFER_BIT);
    if (!sprites.empty()) memcpy(f.instances.data,sprites.data(),sprites.size()*sizeof(Sprite));
    if (!vertices.empty()) memcpy(f.mesh.data,vertices.data(),vertices.size()*sizeof(MeshVertex));
    VkDescriptorSet particles{};
    descriptors(f,particles);
    auto cmd=f.primary;
    VkCommandBufferBeginInfo bi{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
    bi.flags=VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
    VK_TRY(vkBeginCommandBuffer(cmd,&bi));
    transfers(cmd,f);
    if (particles) {
        vkCmdBindPipeline(cmd,VK_PIPELINE_BIND_POINT_COMPUTE,compute);
        vkCmdBindDescriptorSets(cmd,VK_PIPELINE_BIND_POINT_COMPUTE,computeLayout,0,1,&particles,0,nullptr);
        uint32_t range[]={particleStart,particleEnd-particleStart};
        vkCmdPushConstants(cmd,computeLayout,VK_SHADER_STAGE_COMPUTE_BIT,0,sizeof(range),range);
        vkCmdDispatch(cmd,(range[1]+63)/64,1,1);
        VkMemoryBarrier b{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
        b.srcAccessMask=VK_ACCESS_SHADER_WRITE_BIT; b.dstAccessMask=VK_ACCESS_VERTEX_ATTRIBUTE_READ_BIT;
        vkCmdPipelineBarrier(cmd,VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,VK_PIPELINE_STAGE_VERTEX_INPUT_BIT,0,1,&b,0,nullptr,0,nullptr);
    }
    auto status=vkAcquireNextImageKHR(dev,chain,250000000,f.acquired,VK_NULL_HANDLE,&target);
    if (status==VK_ERROR_OUT_OF_DATE_KHR || status==VK_ERROR_SURFACE_LOST_KHR) {
        lostSurface=status==VK_ERROR_SURFACE_LOST_KHR; dirty=true; return;
    }
    if(status==VK_TIMEOUT || status==VK_NOT_READY) return;
    if(status==VK_SUBOPTIMAL_KHR) dirty=true;
    else VK_TRY(status);
    VkRenderPassBeginInfo rp{VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO};
    rp.renderPass=pass; rp.framebuffer=targets[target].framebuffer; rp.renderArea={{0,0},extent};
    VkClearValue clear{}; clear.color.float32[3]=1;
    rp.clearValueCount=1; rp.pClearValues=&clear;
    vkCmdBeginRenderPass(cmd,&rp,VK_SUBPASS_CONTENTS_SECONDARY_COMMAND_BUFFERS);
    // Each recorder owns its command pool. Preserve painter order even when tasks finish out of order.
    bool parallel=draws.size()>=48;
    if (parallel) {
        std::unique_lock lock(mutex);
        workerEnd=draws.size()/2; workerError=nullptr; busy=true; wake.notify_one();
        lock.unlock();
        std::exception_ptr error;
        try {record(0,0,workerEnd);} catch(...) {error=std::current_exception();}
        lock.lock(); wake.wait(lock,[&]{return !busy;});
        if(error) std::rethrow_exception(error);
        if(workerError) std::rethrow_exception(workerError);
    } else record(0,0,draws.size());
    vkCmdExecuteCommands(cmd,parallel?2:1,f.secondary);
    vkCmdEndRenderPass(cmd);
    VK_TRY(vkEndCommandBuffer(cmd));
    VkPipelineStageFlags wait=VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
    auto& ready=targets[target].complete;
    VkSubmitInfo sub{VK_STRUCTURE_TYPE_SUBMIT_INFO};
    sub.waitSemaphoreCount=1; sub.pWaitSemaphores=&f.acquired; sub.pWaitDstStageMask=&wait;
    sub.commandBufferCount=1; sub.pCommandBuffers=&cmd; sub.signalSemaphoreCount=1; sub.pSignalSemaphores=&ready;
    VK_TRY(vkResetFences(dev,1,&f.fence));
    VK_TRY(vkQueueSubmit(queue,1,&sub,f.fence));
    serial++;
    for(auto* t:pending) t->pending=false;
    pending.clear(); pixels.clear();
    if (pixels.capacity()>(8u<<20)) pixels.shrink_to_fit();
    f.retired.swap(retired);
    VkPresentInfoKHR present{VK_STRUCTURE_TYPE_PRESENT_INFO_KHR};
    present.waitSemaphoreCount=1; present.pWaitSemaphores=&ready;
    present.swapchainCount=1; present.pSwapchains=&chain; present.pImageIndices=&target;
    auto result=vkQueuePresentKHR(queue,&present);
    if(result==VK_ERROR_OUT_OF_DATE_KHR || result==VK_SUBOPTIMAL_KHR || result==VK_ERROR_SURFACE_LOST_KHR) {
        lostSurface=result==VK_ERROR_SURFACE_LOST_KHR; dirty=true;
    } else VK_TRY(result);
}
Renderer::~Renderer() {
    if(worker.joinable()) {
        {std::lock_guard lock(mutex); stop=true; wake.notify_one();}
        worker.join();
    }
    if (dev) {
        vkDeviceWaitIdle(dev);
        clearChain();
        for(auto& f:frames) {
            for(auto p:f.pool) vkDestroyCommandPool(dev,p,nullptr);
            vkDestroyDescriptorPool(dev,f.descriptors,nullptr);
            vkDestroyFence(dev,f.fence,nullptr);
            vkDestroySemaphore(dev,f.acquired,nullptr);
            freeBuffer(f.instances); freeBuffer(f.mesh); freeBuffer(f.staging);
            for(auto& t:f.retired) destroy(*t);
        }
        for(auto& t:retired) destroy(*t);
        for(auto& [id,t]:textures) destroy(*t);
        for(auto& b:blocks) vkFreeMemory(dev,b->memory,nullptr);
        for(auto& kind:pipelines) for(auto p:kind) vkDestroyPipeline(dev,p,nullptr);
        vkDestroyPipeline(dev,compute,nullptr);
        for(auto s:samplers) vkDestroySampler(dev,s,nullptr);
        vkDestroyPipelineLayout(dev,graphicsLayout,nullptr); vkDestroyPipelineLayout(dev,computeLayout,nullptr);
        vkDestroyDescriptorSetLayout(dev,images,nullptr); vkDestroyDescriptorSetLayout(dev,storage,nullptr);
        vkDestroyRenderPass(dev,pass,nullptr);
        vkDestroyDevice(dev,nullptr);
    }
    if(surface) SDL_Vulkan_DestroySurface(instance,surface,nullptr);
    if(instance) vkDestroyInstance(instance,nullptr);
}
} // anonymous
bool active() {return running.load();}
bool start(SDL_Window* window,int width,int height,int mode) {
    try {
        auto r=std::make_unique<Renderer>();
        r->window=window; r->logical[0]=float(width); r->logical[1]=float(height); r->mode=mode;
        r->init();
        renderer=std::move(r);
        viewport(0,0,renderer->extent.width,renderer->extent.height,renderer->extent.width,renderer->extent.height);
        running=true;
        return true;
    } catch(const std::exception& e) {
        SDL_Log("Vulkan initialization: %s",e.what()); return false;
    }
}
void shutdown() {running=false; renderer.reset();}
void setVsync(int mode) {
    if (renderer->mode!=mode) {renderer->mode=mode; renderer->dirty=true;}
}
void viewport(int x,int y,int width,int height,int fullWidth,int fullHeight) {
    Renderer& r=*renderer;
    r.area={float(x),float(fullHeight-y-height),float(width),float(height),0,1};
    r.scale[0]=width/r.logical[0]; r.scale[1]=height/r.logical[1];
    if (r.requestedWidth!=fullWidth || r.requestedHeight!=fullHeight) {
        r.requestedWidth=fullWidth; r.requestedHeight=fullHeight;
        if(fullWidth!=int(r.extent.width) || fullHeight!=int(r.extent.height)) r.dirty=true;
    }
}
int maxTextureSize() {return int(renderer->props.limits.maxImageDimension2D);}
void release(uint32_t id) {
    if(id<=1) return;
    auto node=renderer->textures.extract(id);
    if(!node.empty()) renderer->retired.push_back(std::move(node.mapped()));
}
uint32_t upload(uint32_t previous,int w,int h,const uint32_t* rgba,bool repeat) {
    auto id=renderer->createTexture(w,h,rgba,repeat);
    release(previous); return id;
}
bool read(uint32_t id,int w,int h,uint32_t* rgba) {
    auto& r=*renderer;
    const auto it=r.textures.find(id);
    if(it==r.textures.end() || w!=int(it->second->w) || h!=int(it->second->h)) return false;
    r.readPixels(*it->second,rgba); return true;
}
void draw(const GLVertex* vertices,int count,bool lineStrip,uint32_t texture,int blend,bool linear,bool clamp,int sharp) {
    auto& r=*renderer;
    if (!count) return;
    if (!texture) texture = 1; // 1x1 white texture for untextured commands
    auto flags=r.select(lineStrip?LineStrip:Triangles,texture,linear,clamp,sharp,count,blend);
    for(int i=0;i<count;++i) {
        const auto& v=vertices[i];
        const bool mixedAdditive = blend==2 && v.sz!=0;
        r.vertices.push_back({v.sx,v.sy,flags|(mixedAdditive?256u:0u)|(blend==2?512u:0u),v.color,v.tu,v.tv,{v.uvMinU,v.uvMinV,v.uvMaxU,v.uvMaxV}});
    }
}
void sprite(Sprite s,uint32_t texture,bool additive,bool linear,bool clamp,int sharp,bool particle) {
    auto& r=*renderer;
    if (!texture) texture = 1; // 1x1 white texture for untextured commands
    s.flags=r.select(Quad,texture,linear,clamp,sharp,1,additive ? 1 : 0);
    if (particle) {
        s.flags|=128u;
        r.particleStart=std::min(r.particleStart,uint32_t(r.sprites.size()));
        r.particleEnd=r.sprites.size()+1;
    }
    r.sprites.push_back(s);
}
void present() {
    try {renderer->submit();}
    catch(const std::exception& e) {
        SDL_Log("Vulkan present: %s",e.what());
        renderer->dirty=true;
    }
    renderer->resetScene();
}
} // namespace Sexy::Vulkan
#endif
