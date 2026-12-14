const path=require('node:path');
const fs=require('node:fs');
const {execFileSync}=require('node:child_process');
process.chdir(__dirname);
const unity=process.env.ProgramFiles+'/Unity/Hub/Editor/6000.3.25f1/Editor/Data/PlaybackEngines/AndroidPlayer';
const tools=unity+'/SDK/cmake/3.22.1/bin';
const run=(...args)=>execFileSync(tools+'/cmake.exe',args,{stdio:'inherit'});
run('-S','.','-B','build/arm','-G','Ninja','-DCMAKE_MAKE_PROGRAM='+tools+'/ninja.exe',
    '-DCMAKE_TOOLCHAIN_FILE='+unity+'/NDK/build/cmake/android.toolchain.cmake',
    '-DANDROID_ABI=arm64-v8a','-DANDROID_PLATFORM=android-29','-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON',
    '-DCMAKE_BUILD_TYPE=Release','-DANDROID_STL=c++_static');
run('--build','build/arm','--target','tutorialus','-j','4');
const strip=unity+'/NDK/toolchains/llvm/prebuilt/windows-x86_64/bin/llvm-strip.exe';
execFileSync(strip,['--strip-unneeded','build/arm/libtutorialus.so']);
console.log(fs.statSync('build/arm/libtutorialus.so').size);